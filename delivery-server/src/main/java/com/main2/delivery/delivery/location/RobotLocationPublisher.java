package com.main2.delivery.delivery.location;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.event.RobotLocation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

// 로봇 위치를 Redis 채널로 방송 (저장 안 함, 그 순간 구독 중인 고객 서버만 받음)
// 하나 놓쳐도 1초 뒤 다음 위치가 오므로 실패는 로그만 남기고 넘어감
@Slf4j 
@Component 
@RequiredArgsConstructor 
public class RobotLocationPublisher {

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public void publish(RobotLocation location){
        try{
            redis.convertAndSend(RobotLocation.CHANNEL, jsonMapper.writeValueAsString(location));
        } catch(RuntimeException e) {
            log.warn("로봇 위치 전송 실패 orderId={} : {}", location.orderId(), e.getMessage());
        }
    }
}
