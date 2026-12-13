package com.main2.delivery.customer.service.deliveryfee;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// 동적 배달팁 설정. application.yml 에 없으면 기본값 사용
@Configuration 
public class DeliveryFeeConfig {
    @Bean 
    DeliveryFeePolicy deliveryFeePolicy(
            @Value("${ddip.delivery-fee.k:0.25}") double k,
            @Value("${ddip.delivery-fee.min-multiplier:0.8}") double minMultiplier,
            @Value ("${ddip.delivery-fee.max-multiplier:1.5}") double maxMultiplier){
        return new DeliveryFeePolicy(k, minMultiplier, maxMultiplier);
    }
}
