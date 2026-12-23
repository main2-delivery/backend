package com.main2.delivery.store.dto.correction;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

import com.main2.delivery.store.repository.CorrectionRow;

// [목적] 점주에게 보여줄 보정 제안 한 줄 (DUDU-65)
//  "카페 라떼 · 우유 220ml → 237ml (+7.7%)", 근거로 k(실제 사용 배수)·sd(흔들림)·계산에 쓴 실사 구간 수
public record CorrectionResponse(
    Long suggestionId,
    Long ingredientId,
    String ingredientName,
    String unit,
    Long menuId,
    String menuName,
    Long recipeQty,
    Long newQty,
    BigDecimal changePercent,   // (새 양 − 지금 양) ÷ 지금 양 × 100
    BigDecimal k,
    BigDecimal sd,
    BigDecimal kCommon,         // 재료 공통값 (이 재료를 쓰는 메뉴들이 공통으로 몇 배 쓰나)
    BigDecimal wastePerDay,     // 메뉴와 상관없이 하루에 빠지는 양
    Integer intervalCount,
    LocalDateTime computedAt,
    String status
) {
    public static CorrectionResponse from(CorrectionRow r){
        BigDecimal change = r.recipeQty() == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf((r.newQty() - r.recipeQty()) * 100.0 / r.recipeQty()).setScale(1, RoundingMode.HALF_UP);
        return new CorrectionResponse(r.suggestionId(), r.ingredientId(), r.ingredientName(), r.unit(), r.menuId(), r.menuName(),
                r.recipeQty(), r.newQty(), change, r.k(), r.sd(), r.kCommon(), r.wastePerDay(), r.intervalCount(),
                r.computedAt(), r.status());
    }
}
