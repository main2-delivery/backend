package com.main2.delivery.owner.client;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.event.MenuEvent;
import com.main2.delivery.common.mq.MqNames;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "true")
public class RabbitMenuEventNotifier implements MenuEventNotifier{
    private final RabbitTemplate rabbitTemplate;

    // 실패해도 예외를 던지지 않음 (메뉴 변경은 이미 커밋됨). 놓친 건 복사 재시도로 다시 맞춤

    @Override
    public void send(MenuEvent event){
        try{
            rabbitTemplate.convertAndSend(MqNames.MENU_EXCHANGE, event.eventType().routingKey(), event);
        } catch(AmqpException e){
            log.warn("메뉴 이벤트 발행 실패 eventId={} type={} menuId={} : {}", event.eventId(), event.eventType(), event.menuId(), e.getMessage());
        }
    }

}
