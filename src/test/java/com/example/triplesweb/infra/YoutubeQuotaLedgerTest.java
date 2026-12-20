package com.example.triplesweb.infra;

import com.example.triplesweb.repository.YoutubeQuotaStateRepository;
import com.example.triplesweb.repository.YoutubeQuotaStateRepository.Counts;
import com.example.triplesweb.repository.YoutubeQuotaStateRepository.Row;
import com.example.triplesweb.service.MediaSyncWindow;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class YoutubeQuotaLedgerTest {
    private static final Instant NOW = Instant.parse("2026-12-20T03:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final LocalDate DAY = LocalDate.of(2026, 12, 19);

    @Test
    void admitsWithoutDatabaseAccessAndWritesOnlyOneBatchWhenDirty() {
        var repository = mock(YoutubeQuotaStateRepository.class);
        var ledger = new YoutubeQuotaLedger(CLOCK, repository);
        var client = client(CLOCK, ledger, 8500);
        assertThat(client.liveViewAllowed()).isTrue();
        assertThat(admit(client, "videos.list", 1, YoutubeQuotaBudget.Work.LIVE_VIEW)).isTrue();
        assertThat(admit(client, "channels.list", 1, YoutubeQuotaBudget.Work.DISCOVERY)).isTrue();
        ledger.completeSlice(NOW);
        verifyNoInteractions(repository);

        ledger.flush();
        ledger.flush();
        verify(repository).add(new Row(DAY, new Counts(0, 1, 1, 0, 0, 1, 1), null, null, NOW));
        verify(repository, times(2)).find(DAY);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void restoresCountersPauseAndClaimAfterRecreatingClient() {
        var repository = migratedRepository();
        var first = new YoutubeQuotaLedger(CLOCK, repository);
        var original = client(CLOCK, first, 8500);
        assertThat(first.claimSlice(NOW, NOW)).isTrue();
        assertThat(admit(original, "search.list", 100, YoutubeQuotaBudget.Work.SEARCH)).isTrue();
        assertThat(admit(original, "videos.list", 1, YoutubeQuotaBudget.Work.LIVE_VIEW)).isTrue();
        first.completeSlice(NOW);
        Instant resume = YoutubeDataApiClient.quotaResumeAt(NOW, null);
        first.pause(NOW, resume);
        assertThat(repository.find(DAY).pausedUntil()).isEqualTo(resume);
        assertThat(repository.find(DAY).counts().units()).isZero();
        first.flushOnShutdown();

        var restarted = new YoutubeQuotaLedger(CLOCK, repository);
        restarted.restore();
        var client = client(CLOCK, restarted, 8500);
        assertThat(client.estimatedQuotaUnitsToday()).isEqualTo(101);
        assertThat(client.estimatedQuotaByEndpoint()).containsEntry("search.list", 100L);
        assertThat(client.liveViewUnitsToday()).isOne();
        assertThat(client.quotaPausedUntil()).isEqualTo(resume);
        assertThat(client.dataQuotaPaused()).isTrue();
        assertThat(restarted.completedSlices(NOW)).isOne();
        assertThat(restarted.claimSlice(NOW, NOW)).isFalse();
        assertThat(restarted.status()).isEqualTo(new YoutubeQuotaLedger.Status(true, NOW, 0));
    }

    @Test
    void startupBaselineOnlyAppliesWhenTodayWasNotRestored() {
        var repository = migratedRepository();
        var ledger = new YoutubeQuotaLedger(CLOCK, repository);
        ledger.restore();
        assertThat(client(CLOCK, ledger, 100).searchAllowed()).isFalse();
        repository.add(new Row(DAY, Counts.ZERO, null, null, NOW));
        var restarted = new YoutubeQuotaLedger(CLOCK, repository);
        restarted.restore();
        assertThat(client(CLOCK, restarted, 100).searchAllowed()).isTrue();
    }

    @Test
    void writeFailurePreservesDeltasAndDoesNotBlockAdmissionsOrSlot() {
        var repository = mock(YoutubeQuotaStateRepository.class);
        var ledger = new YoutubeQuotaLedger(CLOCK, repository);
        var client = client(CLOCK, ledger, 8500);
        var outage = new DataAccessResourceFailureException("database unavailable");
        doThrow(outage).doNothing().when(repository).add(any());
        when(repository.claimSlice(DAY, NOW, NOW)).thenThrow(outage);
        assertThat(ledger.claimSlice(NOW, NOW)).isTrue();
        assertThat(ledger.claimSlice(NOW, NOW)).isFalse();
        assertThat(admit(client, "search.list", 100, YoutubeQuotaBudget.Work.SEARCH)).isTrue();
        ledger.flush();
        assertThat(ledger.status().saveFailures()).isEqualTo(2);

        assertThat(admit(client, "videos.list", 1, YoutubeQuotaBudget.Work.LIVE_VIEW)).isTrue();
        ledger.flush();
        verify(repository).add(new Row(DAY, new Counts(100, 1, 0, 0, 0, 1, 0), NOW, null, NOW));
        assertThat(client.estimatedQuotaUnitsToday()).isEqualTo(101);
        assertThat(ledger.status().saveFailures()).isZero();
    }

    @Test
    void readFailureAfterCommittedWriteDoesNotReplayDelta() {
        var repository = mock(YoutubeQuotaStateRepository.class);
        var ledger = new YoutubeQuotaLedger(CLOCK, repository);
        var client = client(CLOCK, ledger, 8500);
        when(repository.find(DAY)).thenThrow(new DataAccessResourceFailureException("read failed"))
                .thenReturn(new Row(DAY, new Counts(0, 2, 0, 0, 0, 0, 0), null, null, NOW));
        assertThat(admit(client, "videos.list", 1, YoutubeQuotaBudget.Work.DISCOVERY)).isTrue();
        ledger.flush();
        assertThat(client.estimatedQuotaUnitsToday()).isOne();
        ledger.flush();
        assertThat(client.estimatedQuotaUnitsToday()).isEqualTo(2);
        verify(repository).add(any());
    }

    @Test
    void overlappingInstancesAddRatherThanReplaceAndGovernorSeesMergedSpend() {
        var repository = migratedRepository();
        repository.add(new Row(DAY, Counts.ZERO, null, null, NOW));
        var first = new YoutubeQuotaLedger(CLOCK, repository);
        var second = new YoutubeQuotaLedger(CLOCK, repository);
        first.restore();
        second.restore();
        var a = client(CLOCK, first, 200);
        var b = client(CLOCK, second, 200);
        assertThat(first.claimSlice(NOW, NOW)).isTrue();
        assertThat(second.claimSlice(NOW, NOW)).isFalse();
        assertThat(admit(a, "search.list", 100, YoutubeQuotaBudget.Work.SEARCH)).isTrue();
        assertThat(admit(b, "search.list", 100, YoutubeQuotaBudget.Work.SEARCH)).isTrue();

        first.flush();
        second.flush();
        first.flush();
        assertThat(repository.find(DAY).counts().search()).isEqualTo(200);
        assertThat(a.estimatedQuotaUnitsToday()).isEqualTo(200);
        assertThat(b.estimatedQuotaUnitsToday()).isEqualTo(200);
        assertThat(a.searchAllowed()).isFalse();
        assertThat(b.searchAllowed()).isFalse();
        assertThat(b.quotaGovernorState()).isEqualTo(YoutubeQuotaBudget.State.SEARCH_AND_VIEWS_PAUSED);
    }

    @Test
    void oneFlushWritesEveryDirtyPacificDay() {
        var repository = mock(YoutubeQuotaStateRepository.class);
        var ledger = new YoutubeQuotaLedger(CLOCK, repository);
        ledger.charge(DAY, "videos.list", 1, false);
        ledger.charge(DAY.plusDays(1), "channels.list", 1, false);
        ledger.flush();
        verify(repository).add(new Row(DAY, new Counts(0, 1, 0, 0, 0, 0, 0), null, null, NOW));
        verify(repository).add(new Row(DAY.plusDays(1), new Counts(0, 0, 1, 0, 0, 0, 0), null, null, NOW));
    }

    @Test
    void completedSliceStaysOnThePacificDayTheSlotStarted() {
        var ledger = new YoutubeQuotaLedger(CLOCK, mock(YoutubeQuotaStateRepository.class));
        Instant slot = Instant.parse("2026-12-20T07:00:00Z");
        Instant afterMidnight = Instant.parse("2026-12-20T08:00:00Z");
        ledger.completeSlice(slot);
        assertThat(ledger.completedSlices(slot)).isOne();
        assertThat(ledger.completedSlices(afterMidnight)).isZero();
    }

    @Test
    void flushAndCleanupStayOffTheMediaSyncPool() throws Exception {
        Scheduled flush = YoutubeQuotaLedger.class.getMethod("flush").getAnnotation(Scheduled.class);
        Scheduled prune = YoutubeQuotaLedger.class.getMethod("prune").getAnnotation(Scheduled.class);
        assertThat(flush.scheduler()).isEmpty();
        assertThat(prune.scheduler()).isEmpty();
        assertThat(flush.fixedDelayString()).isEqualTo("${media.sync.state-flush-ms:60000}");
        assertThat(prune.cron()).isEqualTo("0 5 0 * * *");
        assertThat(prune.zone()).isEqualTo("America/Los_Angeles");
    }

    @Test
    void simultaneousFirstFlushesCanCreateOnlyOneRowWithoutLosingUnits() throws Exception {
        var repository = migratedRepository();
        var one = new Row(DAY, new Counts(0, 1, 0, 0, 0, 0, 0), null, null, NOW);
        var start = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Void> write = () -> {
                start.await(5, TimeUnit.SECONDS);
                repository.add(one);
                return null;
            };
            var first = pool.submit(write);
            var second = pool.submit(write);
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertThat(repository.loadSince(DAY)).singleElement()
                .satisfies(row -> assertThat(row.counts().videos()).isEqualTo(2));
    }

    @Test
    void pacificMidnightStartsNewCountersButRetainsOverlappingSlotAndPause() {
        var repository = migratedRepository();
        Instant slot = Instant.parse("2026-12-20T07:00:00Z");
        Instant midnight = Instant.parse("2026-12-20T08:00:00Z");
        Instant pause = midnight.plusSeconds(120);
        repository.add(new Row(DAY, new Counts(100, 1, 0, 0, 0, 1, 1), slot, pause, slot));
        repository.add(new Row(DAY.minusDays(7), Counts.ZERO, null, null, NOW));
        repository.add(new Row(DAY.minusDays(6), Counts.ZERO, null, null, NOW));

        var after = Clock.fixed(midnight, ZoneOffset.UTC);
        var ledger = new YoutubeQuotaLedger(after, repository);
        ledger.restore();
        var client = client(after, ledger, 8500);
        assertThat(client.estimatedQuotaUnitsToday()).isZero();
        assertThat(ledger.completedSlices(midnight)).isZero();
        assertThat(ledger.status().restored()).isFalse();
        assertThat(client.quotaPausedUntil()).isEqualTo(pause);
        assertThat(ledger.claimSlice(slot, midnight)).isFalse();
        ledger.prune();
        assertThat(repository.find(DAY.minusDays(7))).isNull();
        assertThat(repository.find(DAY.minusDays(6))).isNotNull();
        assertThat(repository.find(DAY).counts().search()).isEqualTo(100);
    }

    private static boolean admit(YoutubeDataApiClient client, String endpoint, int units, YoutubeQuotaBudget.Work work) {
        return Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(client, "admit", endpoint, units, work));
    }

    private static YoutubeDataApiClient client(Clock clock, YoutubeQuotaLedger ledger, int limit) {
        var client = new YoutubeDataApiClient(new RestTemplate());
        var budget = new YoutubeQuotaBudget(clock, new MediaSyncWindow(clock), limit, 4000, 1500);
        client.configureQuota(clock, budget, ledger);
        return client;
    }

    private static YoutubeQuotaStateRepository migratedRepository() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V202612201200__youtube_quota_state.sql")).execute(ds);
        return new YoutubeQuotaStateRepository(new JdbcTemplate(ds));
    }
}
