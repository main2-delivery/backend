package com.main2.delivery.delivery.event;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventNotifier;

import lombok.RequiredArgsConstructor;

// 배달 단계가 바뀐 뒤 커밋되면 고객·업주 서버로 알림 (롤백되면 실행 안 됨)
@Component 
@RequiredArgsConstructor 
public class OrderEventListener {
    
    private final OrderEventNotifier orderEventNotifier;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderEvent(OrderEvent event){
        orderEventNotifier.send(event);
    }
}
