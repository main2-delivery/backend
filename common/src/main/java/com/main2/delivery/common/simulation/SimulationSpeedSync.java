package com.main2.delivery.common.simulation;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

// 시연 배속을 Redis 값과 맞춘다 (DUDU-58): 켜질 때 한 번 + 바뀌었다는 알림을 받으면 바로 + 1분마다 한 번(알림 유실 대비)
// Redis 를 쓰는 서버(고객·업주·배달)에서만 켜짐. 매장 서버는 yml 값만 씀
// 구독 컨테이너를 빈으로 만들지 않는 이유: 서버마다 이미 RedisMessageListenerContainer 빈이 있어(고객·업주) 겹치지 않게 내부에서만 씀
@Slf4j
@Component
@ConditionalOnClass(name = "org.springframework.data.redis.core.StringRedisTemplate")
public class SimulationSpeedSync implements MessageListener {

    private final SimulationSpeed simulationSpeed;
    private final StringRedisTemplate redis;
    private final RedisMessageListenerContainer container = new RedisMessageListenerContainer();

    public SimulationSpeedSync(SimulationSpeed simulationSpeed, StringRedisTemplate redis) {
        this.simulationSpeed = simulationSpeed;
        this.redis = redis;
    }

    @PostConstruct
    void start() {
        reload();
        try {
            container.setConnectionFactory(redis.getConnectionFactory());
            container.addMessageListener(this, new ChannelTopic(SimulationSpeed.CHANNEL));
            container.afterPropertiesSet();
            container.start();
        } catch (RuntimeException e) {
            log.warn("시연 배속 알림 구독 실패 → 1분마다 다시 읽기로만 맞춤: {}", e.getMessage());
        }
    }

    @PreDestroy
    void stop() {
        try {
            container.destroy();
        } catch (Exception e) {
            log.debug("시연 배속 구독 종료 중 오류: {}", e.getMessage());
        }
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        reload();   // 알림 내용보다 Redis 값을 기준으로 (순서가 뒤바뀐 알림 대비)
    }

    // Redis 에 값이 없으면 yml 시작값으로. Redis 가 안 되면 지금 값 유지 (시연 기능 때문에 주문 흐름이 멈추면 안 됨)
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void reload() {
        try {
            String value = redis.opsForValue().get(SimulationSpeed.REDIS_KEY);
            simulationSpeed.apply(value == null ? simulationSpeed.initial() : Double.parseDouble(value));
        } catch (RuntimeException e) {
            log.warn("시연 배속 읽기 실패 → 지금 값 {} 유지: {}", simulationSpeed.speed(), e.getMessage());
        }
    }
}
