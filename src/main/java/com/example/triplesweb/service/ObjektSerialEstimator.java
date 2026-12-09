package com.example.triplesweb.service;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Pure-function serial estimator ported from {@code @apollo/serial-estimation}.
 * Sequential (digital Z) collections track position + offset re-anchored by known serials;
 * reserved (physical A and coupon Z) collections interpolate from the nearest anchor within ±100 token IDs.
 */
public final class ObjektSerialEstimator {

    public enum CollectionKind {
        SEQUENTIAL,
        RESERVED
    }

    public record TokenEntry(long tokenId, Integer reportedSerial, Integer confirmedSerial) {}

    public record SerialEstimate(int serial, boolean estimated) {}

    static final int LOOSE_ANCHOR_RANGE = 100;

    private static final List<Pattern> COUPON_SET_PATTERNS = List.of(
            Pattern.compile("^binary01-(choerry|haseul|heejin|jinsoul|kimlip)-312z$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^atom01-(choerry|jinsoul|kimlip)-(213z|338z)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^cream02-(hayeon|jiwoo|jiyeon|kotone|xinyu|yeonji)-315z$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("^atom02-(chaewon|hayeon|jiyeon|kotone|lynn|nien|shion|yooyeon)-375z$", Pattern.CASE_INSENSITIVE)
    );

    private ObjektSerialEstimator() {}

    public static CollectionKind collectionKind(String slug, String onOffline) {
        if ("offline".equalsIgnoreCase(onOffline == null ? "" : onOffline.trim())) {
            return CollectionKind.RESERVED;
        }
        String normalizedSlug = slug == null ? "" : slug.trim();
        for (Pattern pattern : COUPON_SET_PATTERNS) {
            if (pattern.matcher(normalizedSlug).matches()) {
                return CollectionKind.RESERVED;
            }
        }
        return CollectionKind.SEQUENTIAL;
    }

    public static Map<Long, SerialEstimate> estimateCollectionSerials(CollectionKind kind, List<TokenEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return Map.of();
        }
        List<TokenEntry> sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparingLong(TokenEntry::tokenId));

        if (kind == CollectionKind.RESERVED) {
            return estimateReserved(sorted);
        }
        return estimateSequential(sorted);
    }

    private static Map<Long, SerialEstimate> estimateSequential(List<TokenEntry> sorted) {
        Map<Long, SerialEstimate> result = new LinkedHashMap<>(sorted.size());
        long offset = 0;
        long position = 0;
        for (TokenEntry entry : sorted) {
            position++;
            Integer confirmed = positive(entry.confirmedSerial());
            if (confirmed != null) {
                offset = confirmed - position;
                result.put(entry.tokenId(), new SerialEstimate(confirmed, false));
                continue;
            }
            Integer reported = positive(entry.reportedSerial());
            if (reported != null) {
                offset = reported - position;
                result.put(entry.tokenId(), new SerialEstimate(reported, false));
                continue;
            }
            long estimated = position + offset;
            if (estimated > 0 && estimated <= Integer.MAX_VALUE) {
                result.put(entry.tokenId(), new SerialEstimate((int) estimated, true));
            } else {
                result.put(entry.tokenId(), new SerialEstimate(0, true));
            }
        }
        return result;
    }

    private static Map<Long, SerialEstimate> estimateReserved(List<TokenEntry> sorted) {
        record Anchor(long tokenId, int serial) {}
        List<Anchor> anchors = new ArrayList<>();
        Map<Long, SerialEstimate> result = new LinkedHashMap<>(sorted.size());

        for (TokenEntry entry : sorted) {
            Integer known = knownSerial(entry);
            if (known != null) {
                anchors.add(new Anchor(entry.tokenId(), known));
                result.put(entry.tokenId(), new SerialEstimate(known, false));
            }
        }

        if (anchors.isEmpty()) {
            for (TokenEntry entry : sorted) {
                result.put(entry.tokenId(), new SerialEstimate(0, true));
            }
            return result;
        }

        int anchorIdx = 0;
        for (TokenEntry entry : sorted) {
            if (result.containsKey(entry.tokenId())) continue;
            long tokenId = entry.tokenId();
            while (anchorIdx + 1 < anchors.size()
                    && Math.abs(anchors.get(anchorIdx + 1).tokenId() - tokenId) <= Math.abs(anchors.get(anchorIdx).tokenId() - tokenId)) {
                anchorIdx++;
            }
            Anchor nearest = anchors.get(anchorIdx);
            long diff = tokenId - nearest.tokenId();
            if (Math.abs(diff) <= LOOSE_ANCHOR_RANGE) {
                long estimated = nearest.serial() + diff;
                if (estimated > 0 && estimated <= Integer.MAX_VALUE) {
                    result.put(entry.tokenId(), new SerialEstimate((int) estimated, true));
                    continue;
                }
            }
            result.put(entry.tokenId(), new SerialEstimate(0, true));
        }
        return result;
    }

    private static Integer knownSerial(TokenEntry entry) {
        Integer confirmed = positive(entry.confirmedSerial());
        return confirmed != null ? confirmed : positive(entry.reportedSerial());
    }

    private static Integer positive(Integer value) {
        return value != null && value > 0 ? value : null;
    }
}
