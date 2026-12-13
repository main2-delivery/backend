package com.main2.delivery.customer.event;

import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.event.RobotLocation;
import com.main2.delivery.customer.service.tracking.TrackingService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

// Redis 채널 "ddip:robot-location" 구독 → 추적 화면 SSE 로 전달 (#37)
@Slf4j
@Component
@RequiredArgsConstructor
public class RobotLocationSubscriber implements MessageListener {

    private final JsonMapper jsonMapper;
    private final TrackingService trackingService;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            RobotLocation location = jsonMapper.readValue(message.getBody(), RobotLocation.class);
            trackingService.pushRobotLocation(location);
        } catch (RuntimeException e) {
            log.warn("로봇 위치 수신 실패 : {}", e.getMessage());
        }
    }
}