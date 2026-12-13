package com.main2.delivery.customer.service.deliveryfee;

// 가게 주변 수요·공급 (반경 안 로봇을 기다리는 주문 수, 대기 로봇 수)
public record DeliveryDemand(int waitingOrders, int idleRobots) {
}