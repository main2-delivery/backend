package com.main2.delivery.store.controller.ledger;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.ledger.AdjustReasonResponse;
import com.main2.delivery.store.dto.ledger.AdjustRequest;
import com.main2.delivery.store.dto.ledger.AdjustResponse;
import com.main2.delivery.store.dto.ledger.LedgerPageResponse;
import com.main2.delivery.store.dto.ledger.LedgerPeriodResponse;
import com.main2.delivery.store.dto.ledger.TodayUsageResponse;
import com.main2.delivery.store.service.ledger.LedgerType;
import com.main2.delivery.store.service.ledger.StockLedgerService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import com.main2.delivery.store.support.IdempotencyKey;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/saas/stores/{storeId}")
public class StockLedgerController {
    private final StockLedgerService stockLedgerService;

    @PostMapping("/ingredients/{ingredientId}/adjust")
    public ApiResponse<AdjustResponse> adjust(@PathVariable Long ingredientId,
                                                @Valid @RequestBody AdjustRequest request,
                                                @RequestHeader(value = IdempotencyKey.HEADER, required = false) String idempotencyKey
    ){
        return ApiResponse.ok(stockLedgerService.adjust(ingredientId, request, IdempotencyKey.normalize(idempotencyKey)));
    }

    @GetMapping("/adjust-reasons")
    public ApiResponse<List<AdjustReasonResponse>> adjustReasons(){
        return ApiResponse.ok(stockLedgerService.getAdjustReasons());
    }

    @GetMapping("/ledger")
    public ApiResponse<LedgerPageResponse> ledger(
            @RequestParam(required = false) Long ingredientId,
            @RequestParam(required = false) LedgerType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long before,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size 는 1 이상입니다.")
            @Max(value = 100, message = "size 는 100 이하입니다.") int size){
        return ApiResponse.ok(stockLedgerService.getLedger(ingredientId, type, from, to, before, size));
    }


    // 기간 원장 (원장 탭): from·to 필수, 오래된 순 전부(최대 500줄) + 재료를 고르면 기초·기말
    @GetMapping("/ledger/period")
    public ApiResponse<LedgerPeriodResponse> ledgerPeriod(
            @RequestParam(required = false) Long ingredientId,
            @RequestParam(required = false) LedgerType type,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to){
        return ApiResponse.ok(stockLedgerService.getLedgerPeriod(ingredientId, type, from, to));
    }

    // 오늘 주문 차감 요약 (재고 현황)
    @GetMapping("/ledger/today")
    public ApiResponse<TodayUsageResponse> todayUsage(){
        return ApiResponse.ok(stockLedgerService.getTodayUsage());
    }
}
