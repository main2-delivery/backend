package com.main2.delivery.store.controller.purchaseorder;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderCreateRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderPageResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderReceiveRequest;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderResponse;
import com.main2.delivery.store.dto.purchaseorder.PurchaseOrderUpdateRequest;
import com.main2.delivery.store.service.purchaseorder.PurchaseOrderService;
import com.main2.delivery.store.service.purchaseorder.PurchaseOrderStatus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import com.main2.delivery.store.support.IdempotencyKey;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/saas/stores/{storeId}/purchase-orders")
public class PurchaseOrderController {
    private final PurchaseOrderService purchaseOrderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<PurchaseOrderResponse> create(@Valid @RequestBody PurchaseOrderCreateRequest request){
        return ApiResponse.ok(purchaseOrderService.create(request));
    }

    @GetMapping
    public ApiResponse<PurchaseOrderPageResponse> list(
            @RequestParam(required = false) PurchaseOrderStatus status,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) Long before,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size 는 1 이상입니다.")
            @Max(value = 100, message = "size 는 100 이하입니다.") int size){
        return ApiResponse.ok(purchaseOrderService.getPurchaseOrders(status, supplierId, before, size));
    }

    @GetMapping("/{purchaseOrderId}")
    public ApiResponse<PurchaseOrderResponse> detail(@PathVariable Long purchaseOrderId){
        return ApiResponse.ok(purchaseOrderService.getPurchaseOrder(purchaseOrderId));
    }

    @PutMapping("/{purchaseOrderId}")
    public ApiResponse<PurchaseOrderResponse> update(@PathVariable Long purchaseOrderId,
                                                     @Valid @RequestBody PurchaseOrderUpdateRequest request){
        return ApiResponse.ok(purchaseOrderService.update(purchaseOrderId, request));
    }

    @PostMapping("/{purchaseOrderId}/confirm")
    public ApiResponse<PurchaseOrderResponse> confirm(@PathVariable Long purchaseOrderId){
        return ApiResponse.ok(purchaseOrderService.confirm(purchaseOrderId));
    }

    @PostMapping("/{purchaseOrderId}/cancel")
    public ApiResponse<PurchaseOrderResponse> cancel(@PathVariable Long purchaseOrderId){
        return ApiResponse.ok(purchaseOrderService.cancel(purchaseOrderId));
    }

    @PostMapping("/{purchaseOrderId}/receive")
    public ApiResponse<PurchaseOrderResponse> receive(@PathVariable Long purchaseOrderId,
                                                      @Valid @RequestBody PurchaseOrderReceiveRequest request,
                                                      @RequestHeader(value = IdempotencyKey.HEADER, required = false) String idempotencyKey){
        return ApiResponse.ok(purchaseOrderService.receive(purchaseOrderId, request, IdempotencyKey.normalize(idempotencyKey)));
    }
}
