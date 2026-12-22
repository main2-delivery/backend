package com.main2.delivery.core.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 주방 모드 (DUDU-117·119)
class StoreKitchenEntityTest {

    private static final LocalDateTime T = LocalDateTime.of(2026, 12, 23, 12, 0);

    @Test
    @DisplayName("처음엔 기본(MANUAL), 바꾸면 시각이 남고, 같은 값으로 다시 바꾸면 시각은 그대로")
    void mode() {
        StoreKitchenEntity k = StoreKitchenEntity.of(10L);
        assertEquals(KitchenMode.MANUAL, k.getKitchenMode());
        assertNull(k.getModeChangedAt());

        k.changeMode(KitchenMode.BUSY, T);
        assertEquals(KitchenMode.BUSY, k.getKitchenMode());
        assertEquals(T, k.getModeChangedAt());

        k.changeMode(KitchenMode.BUSY, T.plusMinutes(5));
        assertEquals(T, k.getModeChangedAt());

        k.changeMode(KitchenMode.AUTO, T.plusMinutes(10));
        assertEquals(KitchenMode.AUTO, k.getKitchenMode());
        assertEquals(T.plusMinutes(10), k.getModeChangedAt());

        assertThrows(IllegalArgumentException.class, () -> k.changeMode(null, T));
    }
}
