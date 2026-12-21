package com.main2.delivery.common.simulation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class SimulationSpeedTest {

    @Test
    @DisplayName("배속 20: 조리 15분 → 실제 45초, 실제 45초 → 화면 15분")
    void convert() {
        SimulationSpeed speed = new SimulationSpeed(20);

        assertThat(speed.toReal(Duration.ofMinutes(15))).isEqualTo(Duration.ofSeconds(45));
        assertThat(speed.toVirtual(Duration.ofSeconds(45))).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    @DisplayName("배속 1이면 실제와 같음, 범위 밖 값은 1~60 안으로")
    void clamp() {
        SimulationSpeed speed = new SimulationSpeed(1);
        assertThat(speed.toReal(Duration.ofMinutes(15))).isEqualTo(Duration.ofMinutes(15));

        speed.apply(500);
        assertThat(speed.speed()).isEqualTo(60);
        speed.apply(0);
        assertThat(speed.speed()).isEqualTo(1);

        assertThat(SimulationSpeed.isValid(20)).isTrue();
        assertThat(SimulationSpeed.isValid(0.5)).isFalse();
        assertThat(SimulationSpeed.isValid(61)).isFalse();
    }

    @Test
    @DisplayName("Redis 값이 있으면 그 값, 없으면 yml 시작값, Redis 장애면 지금 값 유지")
    @SuppressWarnings("unchecked")
    void reloadFromRedis() {
        SimulationSpeed speed = new SimulationSpeed(1);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        SimulationSpeedSync sync = new SimulationSpeedSync(speed, redis);

        given(redis.opsForValue()).willReturn(values);
        given(values.get(SimulationSpeed.REDIS_KEY)).willReturn("20.0");
        sync.reload();
        assertThat(speed.speed()).isEqualTo(20);

        willThrow(new RedisConnectionFailureException("down")).given(redis).opsForValue();
        sync.reload();
        assertThat(speed.speed()).isEqualTo(20);

        willReturn(values).given(redis).opsForValue();
        given(values.get(SimulationSpeed.REDIS_KEY)).willReturn(null);
        sync.reload();
        assertThat(speed.speed()).isEqualTo(1);
    }
}
