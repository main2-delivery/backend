package com.main2.delivery.owner.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import com.main2.delivery.core.event.RobotLocation;
import com.main2.delivery.owner.admin.AdminRobotLocationSubscriber;

// Redis Pub/Sub 구독 (#53): 서버가 켜지면 로봇 위치 채널을 듣기 시작 (고객 서버 RedisSubscribeConfig와 같은 방식)
// 거점 복귀 위치 채널(#128)도 같은 구독자로: 관제 지도에서 복귀하는 로봇도 움직이게 (고객 서버는 이 채널을 안 들음)
@Configuration
public class AdminRedisSubscribeConfig {

    @Bean
    RedisMessageListenerContainer redisMessageListenerContainer(RedisConnectionFactory connectionFactory,
            AdminRobotLocationSubscriber adminRobotLocationSubscriber) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(adminRobotLocationSubscriber, new ChannelTopic(RobotLocation.CHANNEL));
        container.addMessageListener(adminRobotLocationSubscriber, new ChannelTopic(RobotLocation.RETURN_CHANNEL));
        return container;
    }
}
