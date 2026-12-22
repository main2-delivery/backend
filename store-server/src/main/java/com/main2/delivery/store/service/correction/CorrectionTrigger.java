package com.main2.delivery.store.service.correction;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 실사 저장이 커밋된 뒤, 따로(비동기) 보정 계산 (DUDU-65)
//  - 커밋 뒤에만 실행: 실사 저장이 취소되면 계산도 안 함
//  - 다른 스레드: 점주는 실사 저장 응답을 바로 받고, 제안은 잠시 뒤 생김
//  - 실패(ml-python 꺼짐 등)해도 실사 저장에는 영향 없음. 기록만 남기고, 다음 실사 때 전체 이력으로 다시 계산
@Slf4j
@Component
@RequiredArgsConstructor
public class CorrectionTrigger {
    private final StockCorrectionService correctionService;

    @Async("correctionExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onStocktakeSaved(StocktakeSavedEvent event){
        CurrentTenant tenant = new CurrentTenant(event.storeId(), event.schemaName());
        try{
            TenantContext.run(tenant, () -> correctionService.recompute(event.ingredientId()));
        } catch (RuntimeException e){
            log.warn("실사 보정 계산 실패 (다음 실사 때 다시) storeId={} ingredientId={} : {}",
                    event.storeId(), event.ingredientId(), e.getMessage());
        }
    }
}
