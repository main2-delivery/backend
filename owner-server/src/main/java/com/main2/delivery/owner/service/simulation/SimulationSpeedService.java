package com.main2.delivery.owner.service.simulation;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.owner.dto.simulation.SimulationSpeedResponseDto;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.order.OrderRepository;

import lombok.RequiredArgsConstructor;

// 시연 배속 조회·변경 (DUDU-58). 변경은 관리자 화면에서만, 값은 Redis 한 곳 → 서버 3개가 같이 씀
@Service
@RequiredArgsConstructor
public class SimulationSpeedService {

    // 조리 예정 시각은 접수 때 배속으로 정해짐 → 조리 중에 배속이 바뀌면 남은 시간이 튐. 그래서 이 상태가 있으면 못 바꿈
    private static final Set<OrderStatus> COOKING = EnumSet.of(OrderStatus.ACCEPTED, OrderStatus.COOKING);
    // 접수한 지 이보다 오래된 조리 중 주문은 테스트하다 남은 주문으로 보고 무시 (DUDU-137). 조리 시간은 최대 90분
    static final Duration STALE = Duration.ofHours(2);

    private final SimulationSpeed simulationSpeed;
    private final StringRedisTemplate redis;
    private final OrderRepository orderRepository;

    public SimulationSpeedResponseDto get() {
        return new SimulationSpeedResponseDto(simulationSpeed.speed());
    }

    public SimulationSpeedResponseDto change(Double speed) {
        if (speed == null || !SimulationSpeed.isValid(speed)) {
            throw new BusinessException(OwnerErrorCode.SIMULATION_INVALID_SPEED);
        }
        if (speed == simulationSpeed.speed()) {
            return get();   // 같은 값이면 할 일 없음 (조리 중이어도 괜찮음)
        }
        if (orderRepository.existsByStatusInAndAcceptedAtAfter(COOKING, LocalDateTime.now().minus(STALE))) {
            throw new BusinessException(OwnerErrorCode.SIMULATION_COOKING_IN_PROGRESS);
        }
        String value = String.valueOf(speed);
        redis.opsForValue().set(SimulationSpeed.REDIS_KEY, value);
        redis.convertAndSend(SimulationSpeed.CHANNEL, value);   // 다른 서버들이 바로 다시 읽게
        simulationSpeed.apply(speed);                           // 이 서버는 알림을 기다리지 않고 바로
        return get();
    }
}
