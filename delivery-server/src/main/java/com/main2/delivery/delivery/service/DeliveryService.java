package com.main2.delivery.delivery.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.util.GeoMath;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DeliveryStatus;
import com.main2.delivery.core.entity.OrderEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.entity.RobotStatus;
import com.main2.delivery.core.event.OrderEvent;
import com.main2.delivery.core.event.OrderEventType;
import com.main2.delivery.delivery.dto.DeliveryResponse;
import com.main2.delivery.delivery.dto.RobotResponse;
import com.main2.delivery.delivery.exception.DeliveryErrorCode;
import com.main2.delivery.delivery.repository.DeliveryRepository;
import com.main2.delivery.delivery.repository.OrderRepository;
import com.main2.delivery.delivery.repository.RobotRepository;
import com.main2.delivery.delivery.robot.RobotBattery;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 배달 단계 처리 (#101). 단계마다 주문 상태를 함께 바꾸고, 커밋 뒤에 고객·업주 서버로 알림
//   조리 완료 수신 → WAITING (주문 COOKED)
//   assign        → ASSIGNED (주문 COOKED 그대로)   이벤트 DELIVERY_ASSIGNED
//   start         → DELIVERING (주문 DELIVERING)    이벤트 DELIVERY_STARTED
//   complete      → DELIVERED (주문 DELIVERED)      이벤트 DELIVERY_COMPLETED
// 자동 배차·이동(#37)도 이 메서드들을 부른다
@Slf4j 
@Service 
@RequiredArgsConstructor 
public class DeliveryService {
    
    private final DeliveryRepository deliveryRepository;
    private final OrderRepository orderRepository;
    private final RobotRepository robotRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final RobotBattery robotBattery;

    // 조리 완료를 받으면 배차 대기 배달을 만든다. 이미 있으면 그대로 둔다 (이벤트 재전송 대비)
    @Transactional 
    public void createWaiting(Long orderId){
        if(deliveryRepository.existsByOrderId(orderId)){
            log.info("이미 배달이 있는 주문 orderId={}", orderId);
            return;
        }

        OrderEntity order = orderRepository.findWithStoreById(orderId).orElse(null);

        if(order == null){
            log.warn("조리 완료 이벤트의 주문을 찾을 수 없음 orderId={}", orderId);
            return;
        }
        if(order.getStatus() != OrderStatus.COOKED){
            log.warn("조리 완료 상태가 아닌 주문 orderId={} status={}", orderId, order.getStatus());
            return;
        }
        DeliveryEntity delivery = deliveryRepository.save(DeliveryEntity.waitingFor(order));
        log.info("배차 대기 등록 orderId={} deliveryId={}", orderId, delivery.getId());
    }

    // 로봇 배정: WAITING -> ASSIGNED. 로봇은 대기 -> 배달 중
    @Transactional 
    public DeliveryResponse assign(Long orderId, Long robotId){
        DeliveryEntity delivery = findDelivery(orderId);
        requireStatus(delivery, DeliveryStatus.WAITING);
        RobotEntity robot = robotRepository.findById(robotId)
                .orElseThrow(() -> new BusinessException(DeliveryErrorCode.ROBOT_NOT_FOUND));
        // 대기 로봇, 또는 거점 충전 중인데 배터리가 충분한 로봇 (DUDU-137)
        boolean chargingButReady = robot.getStatus() == RobotStatus.CHARGING && robotBattery.dispatchableWhileCharging(robot);
        if(!robot.isIdle() && !chargingButReady){
            throw new BusinessException(DeliveryErrorCode.ROBOT_NOT_IDLE);
        }  
        double distance = GeoMath.meters(robot.getLat(), robot.getLng(), 
                delivery.getPickupLat(), delivery.getPickupLng());
        robot.startDelivery();
        delivery.assign(robot, LocalDateTime.now(), (int) Math.round(distance));

        publish(OrderEventType.DELIVERY_ASSIGNED, delivery);
        return DeliveryResponse.from(delivery);
    }

    // 가게에서 출발: ASSIGNED -> DELIVERING. 주문도 DELIVERING
    @Transactional 
    public DeliveryResponse start(Long orderId){
        DeliveryEntity delivery = findDelivery(orderId);
        requireStatus(delivery, DeliveryStatus.ASSIGNED);
        LocalDateTime now = LocalDateTime.now();
        delivery.start(now);
        delivery.getRobot().moveTo(delivery.getPickupLat(), delivery.getPickupLng()); // 가게에 도착해 싣고 출발

        OrderEntity order = delivery.getOrder();
        order.setStatus(OrderStatus.DELIVERING);

        publish(OrderEventType.DELIVERY_STARTED, delivery);
        return DeliveryResponse.from(delivery);
    }

     // 배달 완료: DELIVERING → DELIVERED. 주문도 DELIVERED(리뷰 작성 가능), 로봇은 배달지에서 대기로 (배터리가 기준 밑이면 거점 복귀)
     // 수동 완료 API용: 실제로 움직인 거리를 모르니 가게 → 고객 집 직선거리만큼 배터리 차감
    @Transactional 
    public DeliveryResponse complete(Long orderId) {
        DeliveryEntity delivery = findDelivery(orderId);
        double meters = GeoMath.meters(delivery.getPickupLat(), delivery.getPickupLng(),
                delivery.getDropoffLat(), delivery.getDropoffLng());
        return complete(delivery, meters);
    }

    // 이동 시뮬레이터용: 이번 배달에서 실제로 움직인 거리(로봇 → 가게 → 고객 집)만큼 배터리 차감
    @Transactional 
    public DeliveryResponse complete(Long orderId, double travelledMeters) {
        return complete(findDelivery(orderId), travelledMeters);
    }

    private DeliveryResponse complete(DeliveryEntity delivery, double travelledMeters) {
        requireStatus(delivery, DeliveryStatus.DELIVERING);
        LocalDateTime now = LocalDateTime.now();
        delivery.complete(now);
        RobotEntity robot = delivery.getRobot();
        robot.finishDelivery(delivery.getDropoffLat(), delivery.getDropoffLng());
        robot.useBattery(robotBattery.usage(travelledMeters));
        if (robotBattery.needsReturn(robot)) {
            robot.startReturn();   // 배달지에서 바로 거점으로: 항상 복귀(DUDU-137) 또는 배터리가 기준 밑(#128)
        }

        OrderEntity order = delivery.getOrder();
        order.setStatus(OrderStatus.DELIVERED);
        order.setCompletedAt(now);

        publish(OrderEventType.DELIVERY_COMPLETED, delivery);
        return DeliveryResponse.from(delivery);
    }

    @Transactional(readOnly = true)
    public DeliveryResponse getDelivery(Long orderId){
        return DeliveryResponse.from(findDelivery(orderId));
    }

    @Transactional(readOnly = true)
    public List<RobotResponse> getRobots(){
        return robotRepository.findAllByOrderByIdAsc().stream()
            .map(robot -> RobotResponse.from(robot))
            .toList();
    }

    private DeliveryEntity findDelivery(Long orderId){
        return deliveryRepository.findByOrderId(orderId)
                .orElseThrow(() -> new BusinessException(DeliveryErrorCode.DELIVERY_NOT_FOUND));
    }

    // 정해진 순서만 허용 (단계 건너뛰기, 이미 끝난 배달은 409)
    private void requireStatus(DeliveryEntity delivery, DeliveryStatus expected){
        if(delivery.getStatus() != expected){
            throw new BusinessException(DeliveryErrorCode.DELIVERY_INVALID_TRANSITION);
        }
    }

    // 트랜잭션 안에서 발행 -> OrderEventListener 가 커밋 뒤에 다른 서버로 보냄 (롤백되면 안 보냄)
    private void publish(OrderEventType type, DeliveryEntity delivery) {
        RobotEntity robot = delivery.getRobot();
        Map<String, Object> payload = Map.of(
            "deliveryId", delivery.getId(),
            "robotId", robot.getId(),
            "robotName", robot.getName());
        eventPublisher.publishEvent(OrderEvent.of(type, delivery.getOrder(), payload));
    }
}
