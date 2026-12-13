package com.main2.delivery.customer.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import com.main2.delivery.core.event.RobotLocation;
import com.main2.delivery.customer.event.RobotLocationSubscriber;

// Redis Pub/Sub 구독: 서버가 켜지면 채널을 듣기 시작하고, 메시지가 오면 구독자 호출
@Configuration 
public class RedisSubscribeConfig {

    @Bean 
    RedisMessageListenerContainer redisMessageListenerContainer(RedisConnectionFactory connectionFactory,
            RobotLocationSubscriber robotLocationSubscriber ){
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(robotLocationSubscriber, new ChannelTopic(RobotLocation.CHANNEL));
        return container;
    }
}
