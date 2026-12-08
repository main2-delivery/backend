package com.main2.delivery.customer.service.deliveryfee;

// 계산된 배달팁 한 건 (가게 기본 배달팁 -> 지금 배달팁)
public record DeliveryFeeQuote (
    int baseFee,        // 가게가 정한 기본 배달팁
    int fee,            // 지금 받을 배달팁 (100원 단위)
    double multiplier,  // 적용 배율
    int demand,         // 반경 안 진행 중 주문 수
    int idleRobots,     // 반경 안 대기 로봇 수
    SurgeLevel level){
        
    }
