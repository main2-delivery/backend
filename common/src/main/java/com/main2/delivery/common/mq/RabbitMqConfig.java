package com.main2.delivery.common.mq;

import java.util.ArrayList;
import java.util.List;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.json.JsonMapper;

// RabbitMQ 공통 설정 (#57): 메시지 JSON 변환 + 교환기·큐·바인딩 선언
// ddip.mq.enabled=true 인 서버에서만 켜짐 (끄면 지금처럼 REST로 동작)
@Configuration
@ConditionalOnProperty(name = "ddip.mq.enabled", havingValue = "true")
public class RabbitMqConfig {

    // 메시지를 JSON으로 주고받음. 스프링이 만든 JsonMapper를 써서 REST 때와 날짜(Instant) 모양이 같음
    // 이 빈이 있으면 RabbitTemplate(보내기)과 @RabbitListener(받기)가 자동으로 이걸 씀
    @Bean
    public MessageConverter rabbitMessageConverter(JsonMapper jsonMapper) {
        return new JacksonJsonMessageConverter(jsonMapper);
    }

    // 교환기·큐·바인딩을 한곳에서 선언. 어느 서버가 먼저 켜지든 같은 모양으로 만들어짐
    // (이미 있으면 그대로 둠. 단, 설정이 다르면 에러 → 모양은 반드시 여기서만 바꿀 것)
    @Bean
    public Declarables orderEventTopology() {
        TopicExchange exchange = new TopicExchange(MqNames.ORDER_EXCHANGE, true, false); // 재시작해도 유지, 자동 삭제 안 함
        DirectExchange deadLetterExchange = new DirectExchange(MqNames.DEAD_LETTER_EXCHANGE, true, false);

        List<Declarable> declarables = new ArrayList<>();
        declarables.add(exchange);
        declarables.add(deadLetterExchange);

        // 업주: 새 주문·취소(고객 서버) + 배달 단계(배달 서버)
        addQueue(declarables, exchange, deadLetterExchange, MqNames.OWNER_QUEUE,
                "order.created", "order.canceled", "delivery.*");
        // 고객: 접수·거절·조리 완료(업주 서버) + 배달 단계(배달 서버)
        addQueue(declarables, exchange, deadLetterExchange, MqNames.CUSTOMER_QUEUE,
                "order.accepted", "order.rejected", "order.cooked", "delivery.*");
        // 배달: 조리 완료(업주 서버) → 배차 시작
        addQueue(declarables, exchange, deadLetterExchange, MqNames.DELIVERY_QUEUE,
                "order.cooked");
        // 매장 관리: 접수(재고 차감)·취소(재고 복원) (DUDU-107)
        addQueue(declarables, exchange, deadLetterExchange, MqNames.STORE_QUEUE,
                "order.accepted", "order.canceled");

        return new Declarables(declarables);
    }

        // 메뉴 이벤트: 업주 서버가 메뉴를 바꾸면 → 매장 관리 서버가 복사본 갱신
    // 실패 보관은 주문과 같은 dead letter 교환기 사용 (키 = 큐 이름이라 섞이지 않음)
    @Bean
    public Declarables menuEventTopology() {
        TopicExchange exchange = new TopicExchange(MqNames.MENU_EXCHANGE, true, false);
        DirectExchange deadLetterExchange = new DirectExchange(MqNames.DEAD_LETTER_EXCHANGE, true, false);

        List<Declarable> declarables = new ArrayList<>();
        declarables.add(exchange);
        declarables.add(deadLetterExchange);

        addQueue(declarables, exchange, deadLetterExchange, MqNames.STORE_MENU_QUEUE, "menu.*");

        return new Declarables(declarables);
    }

    // 큐 하나 + 실패 보관 큐 + 바인딩들
    private void addQueue(List<Declarable> declarables, TopicExchange exchange, DirectExchange deadLetterExchange,
            String queueName, String... routingKeys) {
        // 처리 실패로 버려지는(reject) 메시지는 dead letter 교환기로, 키는 큐 이름으로
        Queue queue = QueueBuilder.durable(queueName)
                .deadLetterExchange(MqNames.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(queueName)
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(MqNames.deadLetterQueue(queueName)).build();

        declarables.add(queue);
        declarables.add(deadLetterQueue);
        declarables.add(BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(queueName));

        for (String routingKey : routingKeys) {
            Binding binding = BindingBuilder.bind(queue).to(exchange).with(routingKey);
            declarables.add(binding);
        }
    }
}