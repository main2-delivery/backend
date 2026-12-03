package com.main2.delivery.customer.controller.internal;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.customer.dto.payment.ReconciliationAcknowledgeRequest;
import com.main2.delivery.customer.dto.payment.ReconciliationRecordResponse;
import com.main2.delivery.customer.dto.payment.ReconciliationReport;
import com.main2.delivery.customer.service.payment.PaymentReconciliationService;

import lombok.RequiredArgsConstructor;

// 운영용 결제 API (공유 키 X-Internal-Api-Key는 common InternalApiKeyFilter가 검사 → 고객은 못 부름)
@RestController 
@RequestMapping ("/internal/payments/reconciliation")
@RequiredArgsConstructor 
public class InternalPaymentController {
    private final PaymentReconciliationService paymentReconciliationService;

    // [1] 대사 바로 실행 + 기록 (새벽 4시 스케줄러와 같은 검사)
    @PostMapping 
    public ApiResponse<ReconciliationReport> reconcile(){
        return ApiResponse.ok(paymentReconciliationService.reconcile());
    }

    // [2] 미해결 불일치 목록
    @GetMapping 
    public ApiResponse<List<ReconciliationRecordResponse>> getUnresolved(){
        return ApiResponse.ok(paymentReconciliationService.getUnresolved());
    }

    // [3] 사람이 확인 처리 + 메모
    @PostMapping("/{id}/acknowledge")
    public ApiResponse<ReconciliationRecordResponse> acknowledge(
            @PathVariable Long id,
            @RequestBody ReconciliationAcknowledgeRequest req){
        return ApiResponse.ok(paymentReconciliationService.acknowledge(id, req));
    }
}
