package com.main2.delivery.store.controller.autoorder;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.IngredientRequest;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.LeadTimeRequest;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.PlanResponse;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.RunResponse;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.SettingRequest;
import com.main2.delivery.store.dto.autoorder.AutoOrderDtos.StatusResponse;
import com.main2.delivery.store.service.autoorder.AutoOrderService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

// [목적] 자동 발주 (DUDU-42). 매장·주인 확인은 TenantInterceptor 가 먼저 함
//  초안은 재고가 줄 때 자동으로 생기고(비동기), 확정은 발주서 화면에서 점주가 함
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/saas/stores/{storeId}/auto-order")
public class AutoOrderController {
    private final AutoOrderService autoOrderService;

    // 켜짐 여부 + 재료별 점검 (안전재고 0, 기본 거래처 없음)
    @GetMapping
    public ApiResponse<StatusResponse> status(){
        return ApiResponse.ok(autoOrderService.getStatus());
    }

    // 가게 자동 발주 켜기·끄기
    @PutMapping("/setting")
    public ApiResponse<StatusResponse> setting(@Valid @RequestBody SettingRequest req){
        return ApiResponse.ok(autoOrderService.setEnabled(req.enabled()));
    }

    // 재료별 켜기·끄기 (enabled = null 이면 기본으로)
    @PutMapping("/ingredients/{ingredientId}")
    public ApiResponse<StatusResponse> ingredient(@PathVariable Long ingredientId, @RequestBody IngredientRequest req){
        return ApiResponse.ok(autoOrderService.setIngredient(ingredientId, req.enabled()));
    }

    // 거래처 배송기간 (초안의 입고 예정일 = 오늘 + 배송기간). null 이면 비움
    @PutMapping("/suppliers/{supplierId}/lead-time")
    public ApiResponse<StatusResponse> leadTime(@PathVariable Long supplierId, @Valid @RequestBody LeadTimeRequest req){
        return ApiResponse.ok(autoOrderService.setLeadTime(supplierId, req.leadTimeDays()));
    }

    // 지금 확인 (안전재고 밑인 자동 발주 재료 전부 다시 계산)
    @PostMapping("/run")
    public ApiResponse<RunResponse> run(){
        return ApiResponse.ok(autoOrderService.run());
    }

    // 자동 발주가 만든 발주서 번호들 (목록에서 '자동' 표시)
    @GetMapping("/purchase-orders")
    public ApiResponse<List<Long>> autoPurchaseOrders(){
        return ApiResponse.ok(autoOrderService.getAutoPurchaseOrderIds());
    }

    // 자동 발주 초안의 근거 (재료별 예측·며칠치·재고·발주량)
    @GetMapping("/purchase-orders/{purchaseOrderId}/plan")
    public ApiResponse<PlanResponse> plan(@PathVariable Long purchaseOrderId){
        return ApiResponse.ok(autoOrderService.getPlan(purchaseOrderId));
    }
}
