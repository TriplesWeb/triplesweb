package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ObjektSerialEstimatorTest {

    @Test
    void sequentialStartsAtOneForNewCollectionAndUsesOffsetFromKnownAnchor() {
        var kind = ObjektSerialEstimator.collectionKind("divine02-kotone-103z", "online");
        assertThat(kind).isEqualTo(ObjektSerialEstimator.CollectionKind.SEQUENTIAL);

        // New collection without any known serials starts at #1
        var fresh = ObjektSerialEstimator.estimateCollectionSerials(kind, List.of(
                new ObjektSerialEstimator.TokenEntry(31668940L, null, null),
                new ObjektSerialEstimator.TokenEntry(31668937L, null, null)
        ));
        assertThat(fresh.get(31668937L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(1, true));
        assertThat(fresh.get(31668940L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(2, true));

        // Anchored collection shifts subsequent unconfirmed tokens by offset = known - position
        var anchored = ObjektSerialEstimator.estimateCollectionSerials(kind, List.of(
                new ObjektSerialEstimator.TokenEntry(100L, 1, null),
                new ObjektSerialEstimator.TokenEntry(105L, 5, null),
                new ObjektSerialEstimator.TokenEntry(110L, null, null)
        ));
        assertThat(anchored.get(100L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(1, false));
        assertThat(anchored.get(105L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(5, false));
        // position=3, offset=5-2=3 => 3+3=6
        assertThat(anchored.get(110L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(6, true));
    }

    @Test
    void sequentialConfirmedSerialOverridesReportedSerialAndReanchorsDrift() {
        var kind = ObjektSerialEstimator.collectionKind("cream02-hayeon-367z", "online");
        var result = ObjektSerialEstimator.estimateCollectionSerials(kind, List.of(
                new ObjektSerialEstimator.TokenEntry(200L, 10, null),
                new ObjektSerialEstimator.TokenEntry(210L, 11, 15),
                new ObjektSerialEstimator.TokenEntry(220L, null, null)
        ));
        assertThat(result.get(210L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(15, false));
        // position=3, offset=15-2=13 => 3+13=16
        assertThat(result.get(220L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(16, true));
    }

    @Test
    void reservedOfflineAndCouponSetsInterpolateWithinLooseAnchorRangeOnly() {
        assertThat(ObjektSerialEstimator.collectionKind("cream02-hayeon-101a", "offline"))
                .isEqualTo(ObjektSerialEstimator.CollectionKind.RESERVED);
        assertThat(ObjektSerialEstimator.collectionKind("binary01-kimlip-312z", "online"))
                .isEqualTo(ObjektSerialEstimator.CollectionKind.RESERVED);
        assertThat(ObjektSerialEstimator.collectionKind("atom02-yooyeon-375z", "online"))
                .isEqualTo(ObjektSerialEstimator.CollectionKind.RESERVED);

        var result = ObjektSerialEstimator.estimateCollectionSerials(
                ObjektSerialEstimator.CollectionKind.RESERVED,
                List.of(
                        new ObjektSerialEstimator.TokenEntry(1000L, 50, null),
                        new ObjektSerialEstimator.TokenEntry(1025L, null, null),
                        new ObjektSerialEstimator.TokenEntry(1200L, null, null)
                )
        );
        assertThat(result.get(1000L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(50, false));
        assertThat(result.get(1025L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(75, true));
        // |1200 - 1000| = 200 > LOOSE_ANCHOR_RANGE (100) => 0 (unconfirmed)
        assertThat(result.get(1200L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(0, true));
    }
}
