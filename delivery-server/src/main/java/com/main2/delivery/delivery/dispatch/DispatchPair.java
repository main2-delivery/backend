package com.main2.delivery.delivery.dispatch;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RobotEntity;

// 배차 짝 하나: 이 배달에 이 로봇 (#111). 전략이 만들고 스케줄러가 명령을 보냄
// 한 번 만들면 안 바뀌는 값이라 record
public record DispatchPair(DeliveryEntity delivery, RobotEntity robot, int distanceM) {
}