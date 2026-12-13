package com.main2.delivery.customer.service.payment;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.PaymentReconciliationEntity;
import com.main2.delivery.core.entity.ReconciliationStatus;
import com.main2.delivery.core.entity.ReconciliationType;
import com.main2.delivery.customer.dto.payment.ReconciliationAcknowledgeRequest;
import com.main2.delivery.customer.dto.payment.ReconciliationItem;
import com.main2.delivery.customer.dto.payment.ReconciliationRecordResponse;
import com.main2.delivery.customer.dto.payment.ReconciliationReport;
import com.main2.delivery.customer.exception.PaymentErrorCode;
import com.main2.delivery.customer.repository.payment.PaymentReconciliationRepository;
import com.main2.delivery.customer.repository.payment.ReconciliationQueryRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 결제 대사 (DUDU-103): 결제·주문·환불 장부가 서로 맞는지 검사하고 기록만 함 (고치지 않음)
// 고치는 건 만료·복구·환불 재시도 스케줄러 → 대사는 그 스케줄러들이 제대로 일했는지 감시
@Slf4j 
@Service 
@RequiredArgsConstructor 
public class PaymentReconciliationService {
    private final ReconciliationQueryRepository reconciliationQueryRepository;
    private final PaymentReconciliationRepository paymentReconciliationRepository;
    private final PaymentReconciliationRecorder paymentReconciliationRecorder;
    private final TossReconciler tossReconciler;

    @Value("${payment.reconcile-toss-enabled:true}")
    private boolean tossEnabled;

    @Value("${payment.reconcile-toss-hours:24}")
    private int tossHours;

    @Value ("${payment.reconcile-stuck-minutes:10}")
    private int stuckMinutes;   // 스케줄러 주기(1분)·기준(2분)보다 넉넉하게: 이만큼 지나도 남아 있으면 스케줄러가 못 고친 것

    @Value("${payment.refund-max-attempts:3}")
    private long maxAttempts;

    // [1] 대사 실행: 검사 -> 기록 저장 -> 로그
    public ReconciliationReport reconcile(){
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cutoff = now.minusMinutes(stuckMinutes);

        List<ReconciliationItem> items = new ArrayList<>();
        items.addAll(reconciliationQueryRepository.findRefundMissing(cutoff, maxAttempts));
        items.addAll(reconciliationQueryRepository.findConfirmStuck(cutoff));
        items.addAll(reconciliationQueryRepository.findRefundStuck(cutoff));
        items.addAll(reconciliationQueryRepository.findUnpaidOrderActive());
        items.addAll(reconciliationQueryRepository.findRefundedOrderActive());
        items.addAll(reconciliationQueryRepository.findBalanceMismatch());

        // 토스 대사: 최근 결제 + 미해결 토스 불일치를 토스 기록과 비교 (토스 장애로 확인 못 한 건은 해결 처리 안 함)
        Set<String> keepOpen = new HashSet<>();
        int tossChecked = 0;
        int tossUnchecked = 0;
        if(tossEnabled){
            TossCheckResult toss = tossReconciler.check(reconciliationQueryRepository.findTossTargets(now.minusHours(tossHours)));
            items.addAll(toss.items());
            tossChecked = toss.checkedCount();
            tossUnchecked = toss.uncheckedPaymentIds().size();
            toss.uncheckedPaymentIds().forEach(id ->
                    keepOpen.add(PaymentReconciliationEntity.openKey(ReconciliationType.TOSS_MISMATCH, id)));
        }

        RecordResult result = paymentReconciliationRecorder.record(items, now, keepOpen);
        ReconciliationReport report = new ReconciliationReport(now, items, result, tossChecked, tossUnchecked);

        // 0건이면 info, 있으면 error(모니터링에서 error 로그로 알림 받기 좋게)
        if(report.getTotal() == 0){
            log.info("결제 대사: 불일치 0건 (이번에 해결 {}건, 토스 확인 {}건·확인 못 함 {}건)",
                    result.resolvedCount(), tossChecked, tossUnchecked);
        }else{
            log.error("결제 대사: 불일치 {}건 (새로 {} · 계속 {} · 해결 {}, 자동처리 대상 {} · 수동확인 {}, 토스 확인 {} · 확인 못 함 {}) {}",
                    report.getTotal(), result.newCount(), result.ongoingCount(), result.resolvedCount(),
                    report.getAutoFixableCount(), report.getManualCount(), tossChecked, tossUnchecked, report.getCounts());
            for(ReconciliationItem item : items){
                log.error("  [{}] orderId={} paymentId={} {}", item.getType(), item.getOrderId(), item.getPaymentId(), item.getDetail());
            }
        }
        return report;
    }

    // [2] 미해결 목록(오래된 순)
    @Transactional (readOnly = true)
    public List<ReconciliationRecordResponse> getUnresolved(){
        return paymentReconciliationRepository.findByStatusInOrderByDetectedAtAsc(PaymentReconciliationRecorder.UNRESOLVED).stream().map(ReconciliationRecordResponse::new).toList();
    }

    // [3] 사람이 확인 처리 + 메모 (해결 여부는 다음 대사가 판단)
    @Transactional 
    public ReconciliationRecordResponse acknowledge(Long id, ReconciliationAcknowledgeRequest req){
        String note = checkRequest(req);
        PaymentReconciliationEntity record = paymentReconciliationRepository.findById(id).orElseThrow(()-> new BusinessException(PaymentErrorCode.RECONCILIATION_NOT_FOUND));
        if(record.getStatus() == ReconciliationStatus.RESOLVED){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT,"이미 해결된 불일치입니다.");
        }
        record.acknowledge(note);
        return new ReconciliationRecordResponse(record);
    }

    private String checkRequest(ReconciliationAcknowledgeRequest req){
        if(req == null || req.getNote() == null || req.getNote().isBlank()){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT,"확인 메모에 입력해 주세요.");
        }
        String note = req.getNote().trim();
        if(note.length() > 255){
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT,"확인 메모는 255자 이하");
        }
        return note;
    }
}
