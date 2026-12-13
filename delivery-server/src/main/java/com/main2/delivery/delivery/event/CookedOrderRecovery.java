package com.main2.delivery.delivery.event;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.delivery.repository.OrderRepository;
import com.main2.delivery.delivery.service.DeliveryService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 조리 완료 이벤트를 놓친 주문 복구 (#110)
// 배달 서버가 꺼져 있을 때 조리 완료되면 REST 이벤트가 사라져서 배달이 영영 안 생김
// → 30초마다 "주문은 COOKED인데 배달이 없는 주문"을 찾아 배차 대기를 만든다 (받는 쪽 안전망)
// 근본 해결은 보내는 쪽 아웃박스(#70). 그 뒤에도 혹시 모를 누락을 잡는 용도로 유지
@Slf4j
@Component
@RequiredArgsConstructor
public class CookedOrderRecovery {

    private static final long GRACE_SECONDS = 30;   // 방금 조리 완료된 주문은 이벤트가 오는 중일 수 있어서 기다림

    private final OrderRepository orderRepository;
    private final DeliveryService deliveryService;

    // 서버가 켜지고 10초 뒤부터, 끝나고 30초마다
    @Scheduled(fixedDelay = 30_000, initialDelay = 10_000)
    public void recover() {
        LocalDateTime before = LocalDateTime.now().minusSeconds(GRACE_SECONDS);
        List<Long> missed = orderRepository.findCookedWithoutDelivery(OrderStatus.COOKED, before);
        for (Long orderId : missed) {
            try {
                // 이미 있으면 건너뜀. 이벤트와 동시에 만들어도 delivery.order_id UNIQUE가 하나만 남김
                deliveryService.createWaiting(orderId);
                log.warn("조리 완료 이벤트 누락 복구 orderId={}", orderId);
            } catch (RuntimeException e) {
                // 한 건 실패가 나머지를 막지 않게. 다음 주기에 다시 시도
                log.warn("누락 복구 실패, 다음 주기에 재시도 orderId={} : {}", orderId, e.getMessage());
            }
        }
    }
}