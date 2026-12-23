package com.main2.delivery.customer.service.tracking;

import com.main2.delivery.common.log.ActivityType;
import com.main2.delivery.common.log.UserActivity;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.customer.service.coupon.CouponRestorer;
import com.main2.delivery.customer.service.eta.EtaCorrectionService;
import com.main2.delivery.customer.service.timedeal.TimeDealService;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.core.entity.NotificationEntity;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.customer.dto.tracking.OrderStatusMessage;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.tracking.TrackingRedisRepository;
import com.main2.delivery.customer.service.notification.NotificationService;
import com.main2.delivery.customer.service.notification.PushService;
import com.main2.delivery.customer.service.payment.PaymentRefundService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 다른 서버에서 온 주문 이벤트 처리 (docs/internal-events.md)
// Sprint 1: InternalOrderEventController가 호출 / Sprint 2(#57): @RabbitListener가 같은 메서드 호출
// HTTP 객체(HttpServletRequest 등)에 의존하지 않음
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventHandler {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final TrackingRedisRepository trackingRedisRepository;
    private final TrackingService trackingService;
    private final NotificationService notificationService;
    private final PushService pushService;
    private final PaymentRefundService paymentRefundService;
    private final OrderRepository orderRepository;
    private final CouponRestorer couponRestorer;
    private final EtaCorrectionService etaCorrectionService;
    // DUDU-113 타임딜: 가게가 타임딜 주문을 거절하면 가게별 거절 횟수 기록
    private final TimeDealService timeDealService;
    // 시연 배속 (DUDU-58): 조리 15분 → 배속 20이면 실제 45초 (점주 화면과 같은 계산)
    private final SimulationSpeed simulationSpeed;

    @UserActivity(type = ActivityType.ORDER_REJECTED, targetId = "#event.orderId()", userId = "#event.userId()",
            condition = "#event.eventType().name() == 'ORDER_REJECTED'")
    public void handle(OrderEvent event) {
        checkEvent(event);

        // [1] 같은 eventId는 한 번만 처리 (REST 재시도·MQ 재전송 대비)
        if (!trackingRedisRepository.markEventProcessed(event.eventId())) {
            log.info("이미 처리한 이벤트 eventId={}", event.eventId());
            return;
        }
        try{
            switch (event.eventType()) {
                // 고객 서버가 보내는 이벤트라 받을 일이 없음
                case ORDER_CREATED, ORDER_CANCELED ->
                        log.warn("고객 서버가 처리하지 않는 이벤트 type={}", event.eventType());
                // 업주 거절: 추적 화면 전달 + 전액 환불 (거절은 접수 전에만 가능)
                case ORDER_REJECTED -> {
                    handleStatusChanged(event);
                    couponRestorer.restore(event.orderId());
                    String reason = stringValue(event.payload(), "reason");
                    paymentRefundService.refundAll(event.orderId(), "업주 거절" + (reason == null ? "" : ": " + reason));
                    // DUDU-113 타임딜: 타임딜 주문이면 가게별 거절 횟수 +1 (보상·수량 복구 없음)
                    // 기록 실패가 환불 흐름을 막지 않게 따로 잡음
                    try {
                        timeDealService.recordReject(event.orderId());
                    } catch (RuntimeException e) {
                        log.warn("타임딜 거절 기록 실패 orderId={} : {}", event.orderId(), e.getMessage());
                    }
                }
                // 배달 완료: 추적 화면 전달 + 이 가게 도착 예측 보정값 학습 (DUDU-41)
                case DELIVERY_COMPLETED -> {
                    handleStatusChanged(event);
                    try {
                        etaCorrectionService.onDelivered(event.orderId(), event.occurredAt());
                    } catch (RuntimeException e) {
                        log.warn("도착 예측 보정 실패 orderId={} : {}", event.orderId(), e.getMessage());   // 보정 실패가 완료 처리를 막지 않게
                    }
                }
                // 업주·배달 서버의 상태 변경(접수·거절·조리 완료 …): 상태 값을 그대로 추적 화면에 전달
                // 새 종류가 생겨도 status만 맞으면 그대로 동작
                default -> handleStatusChanged(event);
            }
        }catch(RuntimeException e){
            trackingRedisRepository.unmarkEventProcessed(event.eventId());
            throw e;
        }
    }

    private void handleStatusChanged(OrderEvent event) {
        // [1-2] 순서가 바뀌어 늦게 온 이벤트는 보내지 않음 (DB는 업주 서버가 먼저 바꿔 둠 → DB가 기준)
        OrderStatus current = orderRepository.findById(event.orderId()).map(OrderEntity::getStatus).orElse(null);
        if (OrderStatusFlow.isStale(event.status(), current)) {
            log.info("늦게 온 이벤트 무시 eventId={} 이벤트 상태={} 현재 상태={}", event.eventId(), event.status(), current);
            return;
        }
        // [2] 접수면 조리 예상 완료 시각 = 발생 시각 + 조리 시간 (서버 간은 Instant, 화면은 서울 시각)
        Integer cookingMinutes = intValue(event.payload(), "cookingMinutes");
        LocalDateTime estimatedReadyAt = trackingRedisRepository.findEstimatedReadyAt(event.orderId());
        if (cookingMinutes != null) {
            LocalDateTime base = event.occurredAt() != null
                    ? LocalDateTime.ofInstant(event.occurredAt(), SEOUL)
                    : LocalDateTime.now(SEOUL);
            estimatedReadyAt = base.plus(simulationSpeed.toReal(Duration.ofMinutes(cookingMinutes)));
            trackingRedisRepository.saveEstimatedReadyAt(event.orderId(), estimatedReadyAt);
        }

        // [3] 구독 중인 앱 화면에 전달
        String reason = stringValue(event.payload(), "reason");
        trackingService.push(new OrderStatusMessage(
                event.orderId(), event.status().name(), cookingMinutes,
                estimatedReadyAt, reason));

        // [4] 알림센터에 저장 (실패해도 주문 상태 전달은 이미 끝나서 로그만 남김)
        NotificationEntity saved = null;
        try {
            saved = notificationService.createFromEvent(event, cookingMinutes, reason);
        } catch (Exception e) {
            log.warn("알림 저장 실패 eventId={}", event.eventId(), e);
        }

        // [5] 저장한 알림을 고객 기기로 푸시 (DB 트랜잭션이 끝난 뒤에 보냄, 실패해도 로그만)
        if (saved != null) {
            try {
                pushService.sendToUser(event.userId(), saved.getTitle(), saved.getBody(), event.orderId());
            } catch (Exception e) {
                log.warn("푸시 발송 실패 eventId={}", event.eventId(), e);
            }
        }
    }

    // 필수값 확인
    private void checkEvent(OrderEvent event) {
        if (event.eventId() == null || event.eventId().isBlank() || event.eventType() == null
                || event.orderId() == null || event.status() == null) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "eventId, eventType, orderId, status는 필수");
        }
    }

    // payload에서 숫자 꺼내기 (JSON 숫자는 Integer/Long 등으로 들어옴)
    private Integer intValue(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        if (value == null) {
            return null;
        }
        return (value instanceof Number number) ? number.intValue() : Integer.valueOf(value.toString());
    }

    private String stringValue(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        return value == null ? null : value.toString();
    }
}