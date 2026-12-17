package com.main2.delivery.common.mq;

// RabbitMQ 교환기·큐 이름 (#57). 보내는 쪽·받는 쪽·설정이 모두 여기 이름만 씀 (오타 방지)
public final class MqNames {

    private MqNames() {
    }

    // 주문 이벤트가 들어오는 입구. 라우팅 키(order.created 등)를 보고 큐로 나눠 줌
    public static final String ORDER_EXCHANGE = "ddip.order-events";

    // 3번 실패한 메시지가 가는 곳 (dead letter exchange)
    public static final String DEAD_LETTER_EXCHANGE = "ddip.order-events.dlx";

    // 서버마다 자기 큐 하나. 서버가 꺼져 있어도 메시지는 여기 쌓여 있다가 켜지면 처리
    public static final String OWNER_QUEUE = "ddip.owner.order-events";
    public static final String CUSTOMER_QUEUE = "ddip.customer.order-events";
    public static final String DELIVERY_QUEUE = "ddip.delivery.order-events";
    public static final String STORE_QUEUE = "ddip.store.order-events";

    // 메뉴 이벤트 입구 (업주 서버 → 매장 관리). 주문과 섞이지 않게 교환기를 따로 둠
    public static final String MENU_EXCHANGE = "ddip.menu-events";
    // 매장 관리 서버의 메뉴 큐 (메뉴 복사본 갱신)
    public static final String STORE_MENU_QUEUE = "ddip.store.menu-events";

    // 실패 보관 큐 이름 = 원래 큐 이름 + .dlq
    public static String deadLetterQueue(String queueName) {
        return queueName + ".dlq";
    }
}