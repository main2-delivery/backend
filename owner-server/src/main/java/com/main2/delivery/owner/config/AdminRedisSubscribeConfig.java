package com.main2.delivery.owner.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import com.main2.delivery.core.event.RobotLocation;
import com.main2.delivery.owner.admin.AdminRobotLocationSubscriber;

// Redis Pub/Sub 구독 (#53): 서버가 켜지면 로봇 위치 채널을 듣기 시작 (고객 서버 RedisSubscribeConfig와 같은 방식)
@Configuration
public class AdminRedisSubscribeConfig {

    @Bean
    RedisMessageListenerContainer redisMessageListenerContainer(RedisConnectionFactory connectionFactory,
            AdminRobotLocationSubscriber adminRobotLocationSubscriber) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(adminRobotLocationSubscriber, new ChannelTopic(RobotLocation.CHANNEL));
        return container;
    }
}
