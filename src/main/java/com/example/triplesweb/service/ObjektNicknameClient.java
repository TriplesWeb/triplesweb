package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.http.HttpRequest;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * objekt.top 공개 API에서 닉네임과 지갑 주소의 짝만 확인한다.
 * 확인된 "없음"은 빈 값으로, 확인하지 못한 경우는 {@link CosmoPublicApi.Unavailable}로 구분한다.
 */
@Component
public class ObjektNicknameClient {

    record Account(String address, String nickname) {}

    private static final Duration SEARCH_WAIT = Duration.ofSeconds(3);
    private static final Duration PROFILE_WAIT = Duration.ofSeconds(2);

    private final MetadataHttpGate gate;
    private final String baseUrl;
    private final boolean enabled;

    @Autowired
    public ObjektNicknameClient(ObjectMapper mapper,
                                @Value("${objekt.api.base-url:https://objekt.top/api/v1}") String baseUrl,
                                @Value("${objekt.nickname-fallback.enabled:true}") boolean enabled,
                                @Value("${objekt.nickname-fallback.min-interval-ms:250}") long intervalMs) {
        this(mapper, baseUrl, enabled, intervalMs, Clock.systemUTC());
    }

    ObjektNicknameClient(ObjectMapper mapper, String baseUrl, boolean enabled, long intervalMs, Clock clock) {
        this.enabled = enabled && baseUrl != null && !baseUrl.isBlank();
        this.gate = new MetadataHttpGate("objekt.top nickname", mapper, this.enabled, intervalMs, clock, false);
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim();
    }

    boolean enabled() {
        return enabled;
    }

    boolean paused() {
        return gate.paused();
    }

    static boolean hasProfileBudget(long deadline) {
        return deadline - System.nanoTime() >= PROFILE_WAIT.toNanos() / 2;
    }

    /** 검색은 앞부분 일치라 다른 이용자도 함께 온다. 닉네임이 같은 한 명만 돌려준다. */
    Optional<Account> findByNickname(String nickname) {
        if (nickname == null || nickname.isBlank() || nickname.length() > 50
                || nickname.chars().anyMatch(Character::isISOControl)) return Optional.empty();
        JsonNode response = gate.execute(request(UriComponentsBuilder.fromUriString(baseUrl)
                .path("/users/search").queryParam("query", "{query}").encode()
                .buildAndExpand(nickname).toUri()), SEARCH_WAIT);
        if (response == null || !response.path("results").isArray()) throw new CosmoPublicApi.Unavailable();

        List<Account> same = new ArrayList<>();
        for (JsonNode row : response.path("results")) {
            JsonNode nickNode = row.path("nickname");
            if (!nickNode.isTextual()) continue;
            String name = nickNode.asText().trim();
            if (!name.equalsIgnoreCase(nickname)) continue;
            String address = CosmoUserCacheService.normalizeAddress(row.path("address").asText(""));
            if (address == null) throw new CosmoPublicApi.Unavailable();
            Account account = new Account(address, name);
            if (!same.contains(account)) same.add(account);
        }
        List<Account> exact = same.stream().filter(account -> account.nickname().equals(nickname)).toList();
        if (exact.size() == 1) return Optional.of(exact.get(0));
        if (same.size() == 1) return Optional.of(same.get(0));
        // 결과가 잘렸거나 여러 계정으로 갈리면 없는 닉네임이라고 단정하지 않는다.
        if (!same.isEmpty() || response.path("hasNext").asBoolean()) throw new CosmoPublicApi.Unavailable();
        return Optional.empty();
    }

    /** @param deadline 여러 주소를 이어서 조회할 때 함께 쓰는 {@link System#nanoTime()} 기준 마감 */
    Optional<String> findByAddress(String address, long deadline) {
        URI uri = UriComponentsBuilder.fromUriString(baseUrl).path("/profiles/{address}").encode()
                .buildAndExpand(address).toUri();
        long own = MetadataHttpGate.deadline(PROFILE_WAIT);
        JsonNode profile = gate.execute(request(uri), PROFILE_WAIT, own - deadline < 0 ? own : deadline);
        if (profile == null) return Optional.empty();
        if (!address.equals(CosmoUserCacheService.normalizeAddress(profile.path("address").asText("")))) {
            throw new CosmoPublicApi.Unavailable();
        }
        JsonNode nickname = profile.path("nickname");
        return nickname.isTextual()
                ? Optional.of(nickname.asText().trim()).filter(CosmoUserCacheService::storableNickname)
                : Optional.empty();
    }

    private static HttpRequest request(URI uri) {
        return HttpRequest.newBuilder(uri).header("User-Agent", "triplesweb/1.0").build();
    }
}
