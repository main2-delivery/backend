package com.main2.delivery.store.service.autoorder;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 재료가 안전재고 밑이 된 게 커밋된 뒤, 따로(비동기) 자동 발주 확인 (DUDU-42). 실사 보정 트리거와 같은 구조
//  - 커밋 뒤에만: 차감·조정이 취소되면 확인도 안 함. 트랜잭션 밖에서 보낸 신호(주문 차감은 커밋이 끝난 뒤 보냄)도 받음
//  - 실패(ml-python 꺼짐 등)해도 차감·조정에는 영향 없음. 하루 한 번 훑기(AutoOrderScheduler)가 다시 시도
@Slf4j
@Component
@RequiredArgsConstructor
public class AutoOrderTrigger {
    private final AutoOrderService autoOrderService;

    @Async("autoOrderExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCheck(AutoOrderCheckEvent event){
        CurrentTenant tenant = new CurrentTenant(event.storeId(), event.schemaName());
        try{
            TenantContext.run(tenant, () -> autoOrderService.checkIngredients(event.ingredientIds()));
        } catch (RuntimeException e){
            log.warn("자동 발주 확인 실패 (하루 한 번 훑기 때 다시) storeId={} : {}", event.storeId(), e.getMessage());
        }
    }
}
