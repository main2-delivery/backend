package com.main2.delivery.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 조리 예측 기록 (DUDU-117): 예측 → 접수 순서, 접수는 한 번만, 배속 범위
class CookingPredictionEntityTest {

    private static final LocalDateTime T = LocalDateTime.of(2026, 12, 23, 12, 0);

    private CookingPredictionEntity predicted() {
        return CookingPredictionEntity.predicted(1L, 10L, CookingRequestMode.BUSY, CookingPredictionSource.MODEL,
                "original", 15.4, 18.3, 20, CookingDecision.AUTO_ELIGIBLE, Map.of("menu_count", 1), T);
    }

    @Test
    @DisplayName("예측을 붙인 주문은 접수 전 상태, 접수하면 배속·약속 분이 남는다")
    void predictThenAccept() {
        CookingPredictionEntity p = predicted();
        assertFalse(p.isAccepted());
        assertNull(p.getSimSpeed());

        p.accept(CookingAcceptKind.AUTO, 20, 20.0, T.plusSeconds(3));

        assertTrue(p.isAccepted());
        assertEquals(CookingAcceptKind.AUTO, p.getAcceptedKind());
        assertEquals(20, p.getPromisedMinutes());
        assertEquals(20.0, p.getSimSpeed());
    }

    @Test
    @DisplayName("한 주문은 두 번 접수 기록할 수 없다")
    void acceptOnce() {
        CookingPredictionEntity p = predicted();
        p.accept(CookingAcceptKind.MANUAL, 15, 1.0, T);

        assertThrows(IllegalStateException.class, () -> p.accept(CookingAcceptKind.AUTO, 20, 1.0, T));
    }

    @Test
    @DisplayName("배속이 1~60 밖이면 접수 기록을 거부한다")
    void speedRange() {
        assertThrows(IllegalArgumentException.class, () -> predicted().accept(CookingAcceptKind.MANUAL, 15, 0.5, T));
        assertThrows(IllegalArgumentException.class, () -> predicted().accept(CookingAcceptKind.MANUAL, 15, 61, T));
    }

    @Test
    @DisplayName("접수 전에는 예측을 바꿀 수 있고, 접수 뒤에는 그대로 둔다")
    void updateOnlyBeforeAccept() {
        CookingPredictionEntity p = predicted();
        assertTrue(p.updatePrediction(CookingRequestMode.NORMAL, CookingPredictionSource.STATS, null,
                12.0, 16.0, 15, CookingDecision.MANUAL, null, T.plusSeconds(1)));
        assertEquals(CookingPredictionSource.STATS, p.getSource());

        p.accept(CookingAcceptKind.MANUAL, 15, 1.0, T.plusSeconds(2));
        assertFalse(p.updatePrediction(CookingRequestMode.BUSY, CookingPredictionSource.MODEL, "v2",
                30.0, 35.0, 35, CookingDecision.REVIEW, null, T.plusSeconds(3)));
        assertEquals(16.0, p.getP75Minutes());
    }

    @Test
    @DisplayName("예측 없이 접수된 주문도 배속을 남긴다 (source=NONE)")
    void acceptedWithoutPrediction() {
        CookingPredictionEntity p = CookingPredictionEntity.acceptedWithoutPrediction(
                2L, 10L, CookingAcceptKind.MANUAL, 25, 20.0, T);

        assertEquals(CookingPredictionSource.NONE, p.getSource());
        assertEquals(CookingRequestMode.NORMAL, p.getRequestMode());
        assertEquals(20.0, p.getSimSpeed());
        assertNull(p.getP50Minutes());
    }
}
