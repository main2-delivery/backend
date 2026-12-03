package com.main2.delivery.delivery;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;


@SpringBootApplication(scanBasePackages = {
        "com.main2.delivery.delivery",
        "com.main2.delivery.common"
})
@EntityScan("com.main2.delivery.core.entity")
public class DeliveryApplication {
    public static void main(String[] args) {
        SpringApplication.run(DeliveryApplication.class, args);
    }
}