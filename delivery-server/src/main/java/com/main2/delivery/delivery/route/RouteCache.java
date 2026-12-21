package com.main2.delivery.delivery.route;

import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DeliveryStatus;
import com.main2.delivery.core.event.DeliveryRoute;
import com.main2.delivery.core.event.RobotLocation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

// 배달 경로를 Redis에 저장 (#53). 관리자 관제·고객 추적 화면이 같은 선을 그리게
// 경로는 단계마다 한 번만 만들어지니 저장도 단계마다 한 번
// (1초 위치와 달리 Pub/Sub가 아니라 값으로 둠: 화면이 언제 열려도 읽을 수 있게)
// 저장이 실패해도 로봇 이동은 계속 (화면에 선만 안 보임)
@Slf4j
@Component
@RequiredArgsConstructor
public class RouteCache {

    private static final Duration TTL = Duration.ofHours(2);   // 비정상 종료로 못 지워도 알아서 사라지게

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public void save(DeliveryEntity delivery, List<RoutePoint> points) {
        try {
            String phase = delivery.getStatus() == DeliveryStatus.ASSIGNED ? RobotLocation.TO_STORE : RobotLocation.TO_CUSTOMER;
            List<double[]> path = points.stream()
                    .map(point -> new double[] {point.position().lat(), point.position().lng()})
                    .toList();
            String json = jsonMapper.writeValueAsString(new DeliveryRoute(delivery.getId(), phase, path));
            redis.opsForValue().set(DeliveryRoute.key(delivery.getId()), json, TTL);
        } catch (RuntimeException e) {
            log.warn("배달 경로 저장 실패 deliveryId={} : {}", delivery.getId(), e.getMessage());
        }
    }

    public void delete(Long deliveryId) {
        try {
            redis.delete(DeliveryRoute.key(deliveryId));
        } catch (RuntimeException e) {
            log.warn("배달 경로 삭제 실패 deliveryId={} : {}", deliveryId, e.getMessage());
        }
    }
}
