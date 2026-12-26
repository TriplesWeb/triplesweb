package com.example.triplesweb.service;

import com.example.triplesweb.util.GravityDisplay;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class GravityStatistics {
    public static final String GRAND = "grand-gravity";
    public static final String EVENT = "event-gravity";

    public record Entry(long id, String title, String type, LocalDateTime start, long como, List<Poll> polls) {}
    public record Poll(boolean combination, long total, List<Choice> choices) {}
    public record Choice(String name, String slot, long como, int rank) {}
    public record Candidate(String name, String koreanName, long como, long appearances, long wins) {}
    public record Period(int key, long count, long grand, long event) {
        public long total() { return grand + event; }
    }
    public record Scale(long top, List<Long> ticks) {
        public List<String> labels() {
            return ticks.stream().map(GravityDisplay::formatTick).toList();
        }
    }
    public record CloseVote(Entry entry, Choice first, Choice second, long difference, double points) {}
    public record Summary(long count, long total, long average, List<Period> periods, List<Candidate> members,
                          List<Candidate> concepts, List<Entry> highest, List<CloseVote> closest) {}

    public static final Comparator<Entry> CHRONOLOGICAL = Comparator
            .comparing(Entry::start, Comparator.nullsFirst(Comparator.naturalOrder())).thenComparingLong(Entry::id);
    private static final Comparator<Entry> BY_COMO = Comparator.comparingLong(Entry::como)
            .thenComparing(CHRONOLOGICAL).reversed();
    private static final Comparator<Choice> BY_RANK = Comparator.comparingInt(Choice::rank)
            .thenComparing(Comparator.comparingLong(Choice::como).reversed())
            .thenComparing(Choice::name);

    private GravityStatistics() {}

    public static Map<String, Object> view(Map<String, Object> source) {
        Map<String, Object> view = GravityDisplay.gravity(source);
        var entry = entry(source);
        String status = (String) view.get("statusLabel");
        String type = switch (entry.type()) {
            case GRAND -> "그랜드 그래비티";
            case EVENT -> "이벤트 그래비티";
            default -> "기타 그래비티";
        };
        String year = entry.start() == null ? "" : String.valueOf(entry.start().getYear());
        view.put("id", entry.id());
        view.put("title", entry.title());
        view.put("typeLabel", type);
        view.put("year", year);
        view.put("start", GravityDisplay.sortTime(entry.start()));
        view.put("comoUsed", entry.como());
        view.put("comoLabel", GravityDisplay.number(entry.como()));
        view.put("activeStatus", "진행 중".equals(status) || "예정".equals(status));
        Set<String> search = new LinkedHashSet<>();
        search.add(entry.title());
        search.add(type);
        search.add(year);
        if (source.get("description") instanceof String description) search.add(description);
        if (GravityDisplay.normalize(entry.title()).contains("encore")) search.add("앙코르");
        for (var poll : entry.polls()) {
            for (var choice : poll.choices()) {
                search.add(choice.name());
                search.addAll(GravityDisplay.koreanNamesIn(choice.name()));
            }
        }
        view.put("searchText", GravityDisplay.normalize(String.join(" ", search)));
        view.put("resultLabel", resultLabel(entry.polls()));
        return view;
    }

    private static String resultLabel(List<Poll> polls) {
        if (polls.size() > 1) return "투표 " + polls.size() + "개";
        if (polls.isEmpty()) return "결과 없음";
        var groups = groups(polls.get(0));
        if (groups.isEmpty()) return "결과 없음";
        List<String> winners = new ArrayList<>();
        for (var choices : groups.values()) {
            var first = choices.get(0);
            long total = choices.stream().mapToLong(Choice::como).sum();
            winners.add(first.name() + " · " + GravityDisplay.percent(first.como(), total) + "%");
        }
        return "1위 " + String.join(" / ", winners);
    }

    /** 0부터 시작해 최댓값을 포함하는 깔끔한 y축 눈금(위→아래 순서)을 계산한다. */
    public static Scale scale(long maxValue) {
        if (maxValue <= 0) return new Scale(0, List.of(0L));
        double rawStep = maxValue / 4.0;
        long step;
        if (rawStep <= 1.0) {
            step = 1L;
        } else {
            double magnitude = Math.pow(10, Math.floor(Math.log10(rawStep)));
            double[] multipliers = magnitude >= 10.0 ? new double[]{1, 2, 2.5, 5, 10} : new double[]{1, 2, 5, 10};
            long chosen = Math.max(1L, Math.round(10 * magnitude));
            for (double multiplier : multipliers) {
                long candidate = Math.max(1L, Math.round(multiplier * magnitude));
                if (candidate >= rawStep) {
                    chosen = candidate;
                    break;
                }
            }
            step = chosen;
        }
        long intervals = Math.max(1L, (maxValue + step - 1) / step);
        long top = intervals * step;
        List<Long> ticks = new ArrayList<>();
        for (long i = intervals; i >= 0; i--) {
            ticks.add(i * step);
        }
        return new Scale(top, List.copyOf(ticks));
    }

    public static Entry entry(Map<String, Object> row) {
        long total = row.get("comoUsed") instanceof Number number ? number.longValue()
                : number(map(row.get("result")), "totalComoUsed");
        return new Entry(number(row, "id"), string(row, "title"), string(row, "type"),
                GravityDisplay.start(row.get("entireStartDate")), total, rows(row.get("polls")).stream()
                .map(GravityStatistics::poll).toList());
    }

    public static Poll poll(Map<?, ?> row) {
        var result = map(row.get("result"));
        var choices = new ArrayList<Choice>();
        boolean combination = "combination-poll".equals(row.get("type"));
        for (var vote : rows(result.get("voteResults"))) {
            int rank = (int) number(vote, "rank");
            if (vote.get("votedChoice") instanceof Map<?, ?> choice) {
                choices.add(new Choice(string(choice, "choiceName"), "", number(choice, "comoUsed"), rank));
            }
            for (var slot : rows(vote.get("votedSlots"))) {
                combination = true;
                choices.add(new Choice(string(slot, "slotChoiceName"), string(slot, "slotName"),
                        number(slot, "comoUsed"), rank));
            }
        }
        return new Poll(combination, number(result, "totalComoUsed"), List.copyOf(choices));
    }

    public static Map<String, List<Choice>> groups(Poll poll) {
        Map<String, List<Choice>> groups = new LinkedHashMap<>();
        for (var choice : poll.choices()) {
            groups.computeIfAbsent(choice.slot(), key -> new ArrayList<>()).add(choice);
        }
        groups.values().forEach(choices -> choices.sort(BY_RANK));
        return groups;
    }

    public static Summary summarize(List<Entry> entries, Integer year) {
        var selected = entries.stream().filter(entry -> year == null ||
                entry.start() != null && entry.start().getYear() == year).toList();
        long total = selected.stream().mapToLong(Entry::como).sum();
        long average = Math.round(selected.stream().mapToLong(Entry::como).filter(como -> como > 0).average().orElse(0));
        Map<Integer, List<Entry>> buckets = new TreeMap<>();
        if (year != null) {
            for (int month = 1; month <= 12; month++) buckets.put(month, new ArrayList<>());
        }
        Map<String, Candidate> candidates = new HashMap<>();
        List<CloseVote> closeVotes = new ArrayList<>();
        for (Entry entry : selected) {
            if (entry.start() != null) {
                int key = year == null ? entry.start().getYear() : entry.start().getMonthValue();
                buckets.computeIfAbsent(key, ignored -> new ArrayList<>()).add(entry);
            }
            for (Poll poll : entry.polls()) {
                rollUp(poll, candidates);
                if (!poll.combination()) {
                    var result = closeVote(entry, poll);
                    if (result != null) closeVotes.add(result);
                }
            }
        }
        var periods = buckets.entrySet().stream().map(bucket -> new Period(bucket.getKey(), bucket.getValue().size(),
                sumType(bucket.getValue(), GRAND), sumType(bucket.getValue(), EVENT))).toList();
        var ranked = candidates.values().stream().sorted(Comparator.comparingLong(Candidate::como).reversed()
                .thenComparing(Candidate::name)).toList();
        return new Summary(selected.size(), total, average, periods,
                ranked.stream().filter(candidate -> !candidate.koreanName().isEmpty()).toList(),
                ranked.stream().filter(candidate -> candidate.koreanName().isEmpty() && candidate.appearances() >= 2)
                        .limit(10).toList(),
                selected.stream().filter(entry -> entry.como() > 0).sorted(BY_COMO).limit(10).toList(),
                closeVotes.stream().sorted(Comparator.comparingDouble(CloseVote::points)
                        .thenComparingLong(CloseVote::difference)
                        .thenComparingLong(vote -> vote.entry().id())).limit(5).toList());
    }

    private static long sumType(List<Entry> entries, String type) {
        return entries.stream().filter(entry -> type.equals(entry.type())).mapToLong(Entry::como).sum();
    }

    private static void rollUp(Poll poll, Map<String, Candidate> candidates) {
        Map<String, Candidate> inPoll = new HashMap<>();
        for (Choice choice : poll.choices()) {
            if (choice.name().isBlank()) continue;
            String korean = GravityDisplay.koreanName(choice.name());
            String name = korean.isEmpty() ? choice.name() : GravityDisplay.englishName(korean);
            var candidate = new Candidate(name, korean, choice.como(), 1, choice.rank() == 1 ? 1 : 0);
            inPoll.merge(name, candidate, (a, b) -> new Candidate(name, korean, a.como() + b.como(), 1,
                    a.wins() + b.wins()));
        }
        inPoll.forEach((name, candidate) -> candidates.merge(name, candidate, (a, b) -> new Candidate(name,
                a.koreanName(), a.como() + b.como(), a.appearances() + b.appearances(), a.wins() + b.wins())));
    }

    private static CloseVote closeVote(Entry entry, Poll poll) {
        var choices = poll.choices().stream().sorted(BY_RANK).toList();
        long sum = choices.stream().mapToLong(Choice::como).sum();
        if (choices.size() < 2 || sum <= 0) return null;
        var first = choices.get(0);
        var second = choices.get(1);
        long difference = first.como() - second.como();
        return new CloseVote(entry, first, second, difference, difference * 100.0 / sum);
    }

    private static Map<?, ?> map(Object value) {
        return value instanceof Map<?, ?> object ? object : Map.of();
    }

    private static List<Map<?, ?>> rows(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        List<Map<?, ?>> rows = new ArrayList<>();
        for (Object item : list) {
            if (item instanceof Map<?, ?> row) rows.add(row);
        }
        return rows;
    }

    private static String string(Map<?, ?> row, String key) {
        return row.get(key) instanceof String value ? value : "";
    }

    private static long number(Map<?, ?> row, String key) {
        return row.get(key) instanceof Number number ? number.longValue() : 0;
    }
}
