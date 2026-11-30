package com.main2.delivery.owner.event;

import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventNotifier;
import com.main2.delivery.owner.dto.order.OrderStatusResponseDto;
import com.main2.delivery.owner.service.order.OrderSseService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

// 이 서버에서 바꾼 주문 상태를 커밋 후에 알림 (롤백되면 실행 안 됨)
@Component
@RequiredArgsConstructor
public class OrderEventListener {

    private final OrderSseService orderSseService;
    private final OrderEventNotifier orderEventNotifier;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOrderEvent(OrderEvent event) {
        orderSseService.push(event.storeId(), "order-status", OrderStatusResponseDto.builder()
                .orderId(event.orderId())
                .status(event.status().name())
                .cookingMinutes(event.payload().get("cookingMinutes") instanceof Integer minutes ? minutes : null)
                .reason((String) event.payload().get("reason"))
                .build());
        orderEventNotifier.send(event);
    }
}
