package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.util.MemberPortraitOptions;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/** Page-scoped public account history. Resolves identity without loading the account's holdings. */
@Service
public class ObjektTransferService {
    private static final long IDENTITY_TTL_NANOS = Duration.ofSeconds(30).toNanos();
    private static final int IDENTITY_CACHE_SIZE = 256;

    private final Map<String, Identity> identities = new LinkedHashMap<>(16, 0.75f, true);
    private final ObjektIndexClient index;
    private final RestClient cosmo;
    private final ArtistSnapshotService artistSnapshot;
    private final BaseObjektTransfers base;
    private final boolean legacyIndexEnabled;

    public ObjektTransferService(ObjektIndexClient index, ArtistSnapshotService artistSnapshot, BaseObjektTransfers base,
            @Value("${gravity.cosmo-api-base-url:https://api.cosmo.fans}") String cosmoUrl) {
        this(index, artistSnapshot, base, cosmoUrl, true);
    }

    @Autowired
    public ObjektTransferService(ObjektIndexClient index, ArtistSnapshotService artistSnapshot, BaseObjektTransfers base,
            @Value("${gravity.cosmo-api-base-url:https://api.cosmo.fans}") String cosmoUrl,
            @Value("${objekt.legacy-index.enabled:false}") boolean legacyIndexEnabled) {
        this.index = index;
        this.base = base;
        this.artistSnapshot = artistSnapshot;
        this.legacyIndexEnabled = legacyIndexEnabled;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(6));
        cosmo = RestClient.builder().baseUrl(cosmoUrl).requestFactory(factory).build();
    }

    public boolean baseEnabled() {
        return base.enabled();
    }

    public Map<String, Object> account(String nickname, String timestamp, String id) {
        return account(nickname, timestamp, id, false);
    }

    public Map<String, Object> account(String nickname, String timestamp, String id, boolean useBase) {
        if (nickname == null || nickname.isBlank() || nickname.length() > 40
                || nickname.chars().anyMatch(Character::isWhitespace) || nickname.contains("/"))
            throw new IllegalArgumentException("닉네임을 올바르게 입력해 주세요.");
        if (timestamp.isBlank() != id.isBlank() || id.length() > 200)
            throw new IllegalArgumentException("다음 페이지 정보가 올바르지 않습니다.");
        if (!timestamp.isBlank()) {
            try { Instant.parse(timestamp); }
            catch (RuntimeException e) { throw new IllegalArgumentException("다음 페이지 정보가 올바르지 않습니다."); }
        }
        String address = addressFor(nickname);
        if (address == null) return Map.of("status", "not_found");
        if (useBase) {
            // Preserve the account visibility rule before exposing Base results on the site.
            // 운영 검증 후 삭제 예정: legacyIndexEnabled=false 기본값에서는 objekt.top hide 조회를 호출하지 않는다.
            if (legacyIndexEnabled && index.accountHistory(address, "", "").path("hide").asBoolean()) {
                return Map.of("status", "hidden");
            }
            return base.account(address.toLowerCase(Locale.ROOT), id);
        }
        if (!legacyIndexEnabled) {
            // 운영 검증 후 삭제 예정: 레거시 objekt.top 계정 전송 내역 조회 격리
            return Map.of("status", "unavailable");
        }
        JsonNode response = index.accountHistory(address, timestamp, id);
        if (response.path("hide").asBoolean()) return Map.of("status", "hidden");
        List<Map<String, Object>> rows = new ArrayList<>();
        JsonNode results = response.path("results");
        List<Artist> artists = results.isEmpty() ? List.of() : artistSnapshot.findAll();
        for (JsonNode item : results) {
            JsonNode transfer = item.path("transfer"), card = item.path("objekt");
            String from = transfer.path("from").asText(""), to = transfer.path("to").asText("");
            if (!from.matches("0x[0-9a-fA-F]{40}") || !to.matches("0x[0-9a-fA-F]{40}")
                    || (!address.equalsIgnoreCase(from) && !address.equalsIgnoreCase(to)))
                throw new IllegalStateException("계정과 전송 내역이 일치하지 않습니다.");
            String direction = address.equalsIgnoreCase(from) ? (address.equalsIgnoreCase(to) ? "자기 전송" : "보냄") : "받음";
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("timestamp", parseTime(transfer.path("timestamp").asText("")));
            row.put("direction", direction);
            boolean spin = direction.equals("보냄") && to.equalsIgnoreCase(BaseObjektTransfers.SPIN);
            row.put("action", spin ? "spin" : from.equalsIgnoreCase("0x" + "0".repeat(40)) ? "mint" : "transfer");
            if (spin) row.put("spinOutcome", "unknown");
            row.put("collectionId", safeText(card.path("collectionId")));
            row.put("fromNickname", safeText(item.path("nickname").path("from")));
            row.put("toNickname", safeText(item.path("nickname").path("to")));
            String member = safeText(card.path("member"));
            row.put("member", member);
            for (String field : List.of("season", "collectionNo", "class")) row.put(field, safeText(card.path(field)));
            MemberPortraitOptions.addObjektMemberPresentation(row, artists);
            row.put("memberSearch", MemberPortraitOptions.memberSearchTerms(member));
            row.put("memberNumbers", MemberPortraitOptions.objektMemberNumbers(member));
            row.put("thumbnailImage", safeImage(card.path("thumbnailImage")));
            JsonNode serial = card.path("serial");
            if (serial.isIntegralNumber() && serial.canConvertToLong() && serial.asLong() > 0) row.put("reportedSerial", serial.asLong());
            rows.add(Collections.unmodifiableMap(row));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "available"); result.put("source", "objekt.top"); result.put("transfers", List.copyOf(rows));
        JsonNode cursor = response.path("nextCursor");
        boolean more = !cursor.isMissingNode() && !cursor.isNull();
        if (more) {
            String nextTime = parseTime(cursor.path("timestamp").asText("")), nextId = cursor.path("id").asText("");
            if (nextId.isBlank() || nextId.length() > 200 || rows.isEmpty()
                    || (nextTime.equals(timestamp) && nextId.equals(id)))
                throw new IllegalStateException("다음 페이지를 확인하지 못했습니다.");
            result.put("cursorTimestamp", nextTime); result.put("cursorId", nextId);
        }
        result.put("hasNext", more);
        return result;
    }

    private String addressFor(String nickname) {
        synchronized (identities) {
            Identity cached = identities.get(nickname);
            if (cached != null && System.nanoTime() - cached.loadedAt() < IDENTITY_TTL_NANOS) {
                return cached.address();
            }
        }

        JsonNode profile;
        try {
            profile = cosmo.get().uri("/bff/v3/users/by-nickname/{nickname}", nickname).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == 404) return null;
            throw e;
        }
        String address = profile == null ? "" : profile.path("address").asText("");
        if (!address.matches("0x[0-9a-fA-F]{40}")) throw new IllegalStateException("계정을 확인하지 못했습니다.");
        synchronized (identities) {
            identities.put(nickname, new Identity(address, System.nanoTime()));
            if (identities.size() > IDENTITY_CACHE_SIZE) identities.remove(identities.keySet().iterator().next());
        }
        return address;
    }

    private record Identity(String address, long loadedAt) {}

    private static String safeImage(JsonNode node) {
        String value = node.asText("");
        if (value.length() > 2000) return "";
        try {
            java.net.URI uri = java.net.URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null ? value : "";
        } catch (RuntimeException e) { return ""; }
    }

    private static String safeText(JsonNode node) {
        String value = node.asText("");
        if (value.length() > 300) throw new IllegalStateException("전송 응답이 올바르지 않습니다.");
        return value;
    }
    private static String parseTime(String value) {
        try { return Instant.parse(value).toString(); }
        catch (RuntimeException e) { throw new IllegalStateException("전송 일시가 올바르지 않습니다."); }
    }
}
