package com.example.triplesweb.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class GravityService {
    private final ObjectMapper mapper;
    private final Clock clock;
    private final Map<Long, ObjectNode> gravities = new LinkedHashMap<>();
    private final Map<Long, ObjectNode> polls = new LinkedHashMap<>();

    @Autowired
    public GravityService(ObjectMapper mapper) throws IOException {
        this(mapper, Clock.systemUTC());
    }

    GravityService(ObjectMapper mapper, Clock clock) throws IOException {
        this.mapper = mapper;
        this.clock = clock;
        try (var input = new ClassPathResource("data/gravity-archive.json").getInputStream()) {
            for (JsonNode entry : mapper.readTree(input)) {
                ObjectNode gravity = (ObjectNode) entry;
                long id = gravity.path("id").asLong();
                gravity.put("artistId", "tripleS");
                gravity.put("detailUrl", "/cosmo/gravity/" + id);
                gravity.put("bannerImageUrl", safeImage(gravity.path("bannerImageUrl").asText()));
                JsonNode total = gravity.path("result").path("totalComoUsed");
                gravity.put("hasComo", total.isNumber());
                gravity.put("comoUsed", total.asLong());
                for (JsonNode item : gravity.path("polls")) {
                    ObjectNode poll = (ObjectNode) item;
                    poll.put("artistId", "tripleS");
                    poll.put("gravityTitle", gravity.path("title").asText());
                    poll.put("gravityId", id);
                    polls.put(poll.path("id").asLong(), poll);
                }
                gravities.put(id, gravity);
            }
        }
    }

    public List<Map<String, Object>> fetchGravityList(String artistId) {
        if ("artms".equals(artistId) || "idntt".equals(artistId)) {
            throw new ResponseStatusException(HttpStatus.GONE, "이 아티스트의 그래비티 보관 자료가 없습니다.");
        }
        if (!"tripleS".equals(artistId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "지원하지 않는 아티스트입니다.");
        }
        Instant now = clock.instant();
        var entries = new ArrayList<>(gravities.values());
        entries.sort(Comparator.comparingInt(entry -> status(entry, now)));
        return entries.stream().map(entry -> toMap(withStatus(entry, now))).toList();
    }

    public JsonNode fetchGravityDetails(long id) {
        return withStatus(find(gravities, id), clock.instant());
    }

    public JsonNode fetchPollDetails(long id) {
        return find(polls, id).deepCopy();
    }

    private static ObjectNode find(Map<Long, ObjectNode> entries, long id) {
        ObjectNode found = entries.get(id);
        if (found == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "보관 자료를 찾을 수 없습니다.");
        return found;
    }

    private static int status(JsonNode entry, Instant now) {
        if (now.isBefore(Instant.parse(entry.path("entireStartDate").asText()))) return 1;
        return now.isBefore(Instant.parse(entry.path("entireEndDate").asText())) ? 0 : 2;
    }

    private static ObjectNode withStatus(ObjectNode entry, Instant now) {
        return entry.deepCopy().put("statusLabel", switch (status(entry, now)) {
            case 0 -> "진행 중";
            case 1 -> "예정";
            default -> "종료";
        });
    }

    public Map<String, Object> toMap(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) return null;
        return mapper.convertValue(node, new TypeReference<>() {});
    }

    public static String safeImage(String url) {
        return url.startsWith("https://") ? url : "";
    }

    public static String describeApiError(Exception error) {
        if (error instanceof ResponseStatusException response && response.getReason() != null) return response.getReason();
        return "그래비티 보관 자료를 읽을 수 없습니다.";
    }
}
