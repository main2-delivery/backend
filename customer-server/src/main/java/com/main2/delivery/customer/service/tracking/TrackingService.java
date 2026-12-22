package com.main2.delivery.customer.service.tracking;

import java.io.IOException;
import java.util.EnumSet;
import java.util.Set;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.event.RobotLocation;
import com.main2.delivery.customer.dto.tracking.OrderStatusMessage;
import com.main2.delivery.customer.dto.tracking.TrackingResponse;
import com.main2.delivery.customer.exception.OrderErrorCode;
import com.main2.delivery.customer.repository.delivery.DeliveryRepository;
import com.main2.delivery.customer.repository.order.OrderRepository;
import com.main2.delivery.customer.repository.tracking.DeliveryRouteCache;
import com.main2.delivery.customer.repository.tracking.RobotLocationCache;
import com.main2.delivery.customer.repository.tracking.SseEmitterRepository;
import com.main2.delivery.customer.repository.tracking.TrackingRedisRepository;
import com.main2.delivery.customer.service.eta.EtaCorrectionService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j 
@Service 
@RequiredArgsConstructor 
public class TrackingService {
    private static final long TIMEOUT_MS = 30 * 60 * 1000L; // 연결 유지 30분 (끊기면 앱이 다시 구독)
    private static final String EVENT_NAME = "order-status";
    private static final String ROBOT_EVENT_NAME = "robot-location";
    // 더 이상 바뀌지 않는 상태 -> 보내고 연결 정리
    private static final Set<OrderStatus> FINISHED = EnumSet.of(OrderStatus.DELIVERED, OrderStatus.REJECTED, OrderStatus.CANCELED);
    
    private final OrderRepository orderRepository;
    private final TrackingRedisRepository trackingRedisRepository;
    private final SseEmitterRepository sseEmitterRepository;
    private final DeliveryRepository deliveryRepository;
    private final RobotLocationCache robotLocationCache;
    private final EtaCorrectionService etaCorrectionService;
    private final DeliveryRouteCache deliveryRouteCache;

    // [1] 현재 추적 정보 (추적 화면 진입 시 + 앱이 3초마다). 배달·로봇은 배달 서버가 쓴 테이블을 읽기만
    // 로봇 위치는 DB가 아니라 Redis로 받아 둔 실시간 위치 우선 (#37)
    @Transactional(readOnly = true)
    public TrackingResponse getTracking(Long userId, Long orderId){
        OrderEntity order = findMyOrder(userId, orderId);
        DeliveryEntity delivery = deliveryRepository.findByOrderId(orderId).orElse(null);
        return new TrackingResponse(order, trackingRedisRepository.findEstimatedReadyAt(orderId), delivery,
                robotLocationCache.find(orderId),
                delivery == null ? null : deliveryRouteCache.find(delivery.getId()));
    }

    // [2] SSE 구독. 연결 직후 현재 상태를 한번 보내 재연결해도 화면이 일치하게
    public SseEmitter subscribe(Long userId, Long orderId){
        OrderEntity order = findMyOrder(userId, orderId);   // 여기서 DB 커넥션 반납(OSIV off)
        OrderStatusMessage current = new OrderStatusMessage(orderId, order.getStatus().name(), null, trackingRedisRepository.findEstimatedReadyAt(orderId), order.getCancelReason());
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);

        // 이미 끝난 주문: 현재 상태만 주고 닫음
        if(FINISHED.contains(order.getStatus())){
            send(emitter, current);
            emitter.complete();
            return emitter;
        }

        sseEmitterRepository.add(orderId, emitter);
        emitter.onCompletion(() -> sseEmitterRepository.remove(orderId, emitter));  // 정상 종료
        emitter.onTimeout(() -> emitter.complete());                                 // 30분 -> 종료
        emitter.onError(e -> sseEmitterRepository.remove(orderId, emitter));         // 앱이 끊음

        send(emitter, current);
        return emitter;
    }

    // [3] 상태 변경을 이 주문 구독자 전부에게 보냄. 끝난 상태면 연결 정리
    public void push(OrderStatusMessage message){
        Long orderId = message.getOrderId();
        for(SseEmitter emitter : sseEmitterRepository.findByOrderId(orderId)){
            if(!send(emitter, message)){
                sseEmitterRepository.remove(orderId, emitter);  // 보내기 실패 = 끊긴 연결
            }
        }
        if(FINISHED.contains(OrderStatus.valueOf(message.getStatus()))){
            sseEmitterRepository.findByOrderId(orderId).forEach(emitter -> emitter.complete());
            sseEmitterRepository.removeAll(orderId);
            robotLocationCache.remove(orderId);   // 끝난 주문의 로봇 위치도 정리
            etaCorrectionService.forget(orderId);   // 끝난 주문의 도착 예측 캐시도 정리
        }
    }

    // [5] 로봇 위치 (배달 서버 -> Redis Pub/Sub, #37). 1초마다 오므로 보관 + 보내기만 하고, 끊긴 연결만 정리
    public void pushRobotLocation(RobotLocation location){
        location = etaCorrectionService.apply(location);    // 남은 시간 x 가게 보정값
        robotLocationCache.save(location);   // GET /tracking(앱 3초 폴링)용
        Long orderId = location.orderId();
        for (SseEmitter emitter : sseEmitterRepository.findByOrderId(orderId)){
            try{
                emitter.send(SseEmitter.event().name(ROBOT_EVENT_NAME).data(location));
            } catch(IOException | IllegalStateException e) {
                sseEmitterRepository.remove(orderId, emitter);
            }
        }
    }

    // [4] 15초마다 빈 신호 -> 중간에서 연결이 끊기지 않게 + 죽은 연결 정리
    @Scheduled (fixedRate = 15_000)
    public void heartbeat(){
        sseEmitterRepository.findAll().forEach((orderId, list) -> 
                    list.forEach((emitter) -> {
                        try{
                            emitter.send(SseEmitter.event().comment("ping"));
                        }catch(IOException | IllegalStateException e){
                            sseEmitterRepository.remove(orderId, emitter);
                        }
                    }));
    }

    // 네 주문 (남의 주문이면 404)
    private OrderEntity findMyOrder(Long userId, Long orderId){
        return orderRepository.findByIdAndUserId(orderId, userId).orElseThrow(() -> new BusinessException(OrderErrorCode.ORDER_NOT_FOUND));
    }

    // 이벤트 하나 보내기. 실패하면 false
    private boolean send(SseEmitter emitter, OrderStatusMessage message){
        try{
            emitter.send(SseEmitter.event().name(EVENT_NAME).data(message));
            return true;
        }catch(IOException | IllegalStateException e){
            log.debug("SSE 전송 실패 orderId={} : {}", message.getOrderId(), e.getMessage());
            return false;
        }
    }
}