package com.main2.delivery.owner.admin;

import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.event.RobotLocation;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

// Redis 채널 "ddip:robot-location" 구독 → 관리자 관제 SSE로 전달 (#53)
// 배달 서버가 고객 추적용으로 이미 발행하는 채널이라 배달 서버는 손대지 않음 (Pub/Sub는 구독자 모두에게 감)
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminRobotLocationSubscriber implements MessageListener {

    private final JsonMapper jsonMapper;
    private final AdminRobotSseService adminRobotSseService;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        if (!adminRobotSseService.hasSubscribers()) {
            return;   // 관제 화면을 보는 관리자가 없으면 버림 (위치는 1초마다라 누적할 필요 없음)
        }
        try {
            RobotLocation location = jsonMapper.readValue(message.getBody(), RobotLocation.class);
            adminRobotSseService.push(location);
        } catch (RuntimeException e) {
            log.warn("관리자 로봇 위치 수신 실패 : {}", e.getMessage());
        }
    }
}
