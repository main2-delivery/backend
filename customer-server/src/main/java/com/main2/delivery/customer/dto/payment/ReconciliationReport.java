package com.main2.delivery.customer.dto.payment;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.main2.delivery.customer.service.payment.RecordResult;

import lombok.Getter;

// 결제 대사 실행 결과
@Getter 
public class ReconciliationReport {
    private LocalDateTime checkedAt;
    private int total;              // 지금 남아 있는 불일치
    private int autoFixableCount;   // 스케줄러가 고쳐야 했는데 남아 있는 것
    private int manualCount;        // 사람이 확인해야 하는 것
    private int newCount;           // 이번에 처음 발견
    private int ongoingCount;       // 지난번에도 있었던 것
    private int resolvedCount;      // 지난번엔 있었는데 이번엔 없음 (해결)
    private int tossCheckedCount;    // 토스와 비교한 결제 수
    private int tossUncheckedCount;  // 토스 장애로 확인 못 한 결제 수
    private Map<String, Long> counts;
    private List<ReconciliationItem> items;

    public ReconciliationReport(LocalDateTime checkedAt, List<ReconciliationItem> items, RecordResult result, int tossCheckedCount, int tossUncheckedCount){
        this.checkedAt = checkedAt;
        this.total = items.size();
        this.autoFixableCount = (int) items.stream().filter(ReconciliationItem::isAutoFixable).count();
        this.manualCount = this.total - this.autoFixableCount;
        this.newCount = result.newCount();
        this.ongoingCount = result.ongoingCount();
        this.resolvedCount = result.resolvedCount();
        this.counts = items.stream().collect(Collectors.groupingBy(ReconciliationItem::getType,
                LinkedHashMap::new, Collectors.counting()));
        this.items = items;
        this.tossCheckedCount = tossCheckedCount;
        this.tossUncheckedCount = tossUncheckedCount;
    }
}