package com.main2.delivery.owner.service.simulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.simulation.SimulationSpeed;
import com.main2.delivery.owner.exception.OwnerErrorCode;
import com.main2.delivery.owner.repository.order.OrderRepository;

class SimulationSpeedServiceTest {

    SimulationSpeed simulationSpeed = new SimulationSpeed(1);
    StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    ValueOperations<String, String> values = mock(ValueOperations.class);
    OrderRepository orderRepository = mock(OrderRepository.class);
    SimulationSpeedService service = new SimulationSpeedService(simulationSpeed, redis, orderRepository);

    @Test
    @DisplayName("배속 변경: Redis 저장 + 다른 서버에 알림 + 이 서버는 바로 적용")
    void change() {
        given(redis.opsForValue()).willReturn(values);

        assertThat(service.change(20.0).speed()).isEqualTo(20);

        verify(values).set(SimulationSpeed.REDIS_KEY, "20.0");
        verify(redis).convertAndSend(SimulationSpeed.CHANNEL, "20.0");
        assertThat(simulationSpeed.speed()).isEqualTo(20);
    }

    @Test
    @DisplayName("최근 접수한 조리 중 주문이 있으면 배속을 못 바꿈 (남은 시간·학습 정답이 튀지 않게)")
    void blockedWhileCooking() {
        given(orderRepository.existsByStatusInAndAcceptedAtAfter(any(), any())).willReturn(true);

        assertThatThrownBy(() -> service.change(20.0))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(OwnerErrorCode.SIMULATION_COOKING_IN_PROGRESS);
        verify(redis, never()).convertAndSend(anyString(), any());
        assertThat(simulationSpeed.speed()).isEqualTo(1);
    }

    @Test
    @DisplayName("1~60 밖이거나 비어 있으면 400")
    void invalid() {
        assertThatThrownBy(() -> service.change(0.5)).extracting("errorCode").isEqualTo(OwnerErrorCode.SIMULATION_INVALID_SPEED);
        assertThatThrownBy(() -> service.change(61.0)).extracting("errorCode").isEqualTo(OwnerErrorCode.SIMULATION_INVALID_SPEED);
        assertThatThrownBy(() -> service.change(null)).extracting("errorCode").isEqualTo(OwnerErrorCode.SIMULATION_INVALID_SPEED);
    }

    @Test
    @DisplayName("지금과 같은 배속이면 조리 중이어도 그대로 성공 (아무것도 안 바꿈)")
    void sameSpeed() {
        assertThat(service.change(1.0).speed()).isEqualTo(1);
        verify(orderRepository, never()).existsByStatusInAndAcceptedAtAfter(any(), any());
    }

    @Test
    @DisplayName("2시간 넘게 방치된 조리 중 주문은 무시하고 바꿈 (DUDU-137)")
    void staleCookingIgnored() {
        given(redis.opsForValue()).willReturn(values);
        given(orderRepository.existsByStatusInAndAcceptedAtAfter(any(), any())).willReturn(false);

        assertThat(service.change(20.0).speed()).isEqualTo(20);

        ArgumentCaptor<LocalDateTime> after = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(orderRepository).existsByStatusInAndAcceptedAtAfter(any(), after.capture());
        assertThat(after.getValue()).isBefore(LocalDateTime.now().minus(SimulationSpeedService.STALE).plusMinutes(1));
    }
}
