package com.main2.delivery.store.service.ingredient;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 안전재고 수정 트리거 (DUDU-42): 올린 결과 재고가 처음으로 안전재고 밑이 될 때만
class IngredientSafetyStockTriggerTest {

    @Test
    @DisplayName("올려서 밑이 되면 트리거, 원래 밑이었거나 여전히 위면 아님")
    void becameBelow() {
        assertThat(IngredientService.becameBelow(900, 800, 1000)).isTrue();    // 위 → 밑
        assertThat(IngredientService.becameBelow(900, 1000, 1200)).isFalse();  // 원래 밑
        assertThat(IngredientService.becameBelow(900, 500, 800)).isFalse();    // 여전히 위
        assertThat(IngredientService.becameBelow(900, 1000, 500)).isFalse();   // 내림
        assertThat(IngredientService.becameBelow(0, 0, 10)).isTrue();          // 안전재고 0(꺼짐) → 설정
        assertThat(IngredientService.becameBelow(0, 10, 0)).isFalse();         // 0으로 끔
    }
}
