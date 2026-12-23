package com.main2.delivery.store.dto.autoorder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

// [목적] 자동 발주 API 요청·응답 (DUDU-42)
public final class AutoOrderDtos {
    private AutoOrderDtos() {
    }

    // ── 요청 ──
    public record SettingRequest(@NotNull(message = "켜기/끄기 값은 필수입니다.") Boolean enabled) {
    }

    // enabled = null 이면 기본으로 되돌림 (레시피에 쓰이면 켜짐)
    public record IngredientRequest(Boolean enabled) {
    }

    public record LeadTimeRequest(@Min(value = 0, message = "배송기간은 0일 이상입니다.")
                                  @Max(value = 60, message = "배송기간은 60일 이하입니다.") Integer leadTimeDays) {
    }

    // ── 응답 ──
    // 점검 화면 한 줄. problems: SAFETY_STOCK_ZERO(안전재고 0), NO_DEFAULT_SUPPLIER(기본 거래처 없음) → 이 재료는 자동 발주에서 빠짐
    public record IngredientStatus(Long ingredientId, String name, String unit, boolean autoOrder, Boolean autoOrderSet,
                                   boolean inRecipe, long stock, long incoming, long safetyStock, boolean belowSafety,
                                   Long supplierId, String supplierName, Integer leadTimeDays, List<String> problems) {
    }

    public record StatusResponse(boolean enabled, int readyCount, int problemCount, List<IngredientStatus> ingredients) {
    }

    // 거래처 하나에 대한 결과. action: CREATED(초안 만듦), UPDATED(기존 초안 고침), SKIPPED_TODAY(오늘 이미 계산),
    //   NO_ORDER(계산했지만 시킬 양 없음), FAILED(ml-python 실패 등)
    public record RunResult(Long supplierId, String supplierName, String action, Long purchaseOrderId,
                            List<String> triggeredBy, int itemCount, String modelAction, String message) {
    }

    public record RunResponse(boolean enabled, List<RunResult> suppliers) {
    }

    public record PlanItem(Long ingredientId, String name, String unit, String method, int historyDays, int horizonDays,
                           long forecastTotal, List<Long> daily, long stock, long incoming, long safetyStock,
                           long orderQty, long packCount) {
    }

    public record PlanResponse(Long purchaseOrderId, String modelAction, LocalDateTime computedAt, Long triggerIngredientId,
                               LocalDate firstDay, List<PlanItem> items) {
    }
}
