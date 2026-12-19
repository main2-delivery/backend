package com.main2.delivery.store.event;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.event.MenuEvent;
import com.main2.delivery.common.mq.MqNames;
import com.main2.delivery.store.service.menu.MenuSyncService;

import lombok.RequiredArgsConstructor;

// [목적] 매장 관리 메뉴 큐에서 메뉴 변경 받기 (RabbitMQ). 받기만 하고 처리는 MenuSyncService
//  정상 종료 → ack(큐에서 지움) / 예외 → 1초·2초 뒤 재시도, 3번 다 실패하면 ddip.store.menu-events.dlq
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "true")
public class MenuEventMqListener {
    private final MenuSyncService menuSyncService;

    @RabbitListener(queues = MqNames.STORE_MENU_QUEUE)
    public void onMenuEvent(MenuEvent event){
        menuSyncService.apply(event);
    }
}