package com.main2.delivery.delivery.robot;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.RobotEntity;

// 로봇에게 배차 명령을 보내고 수락/거절을 받는 창구 (#111)
// 지금 구현: SimulatedRobotCommander / 실제 로봇이 붙으면 네트워크 명령 + 응답 시간 초과(NO_RESPONSE) 구현체로 교체
public interface RobotCommander {

    // "이 배달 맡아" → 수락이면 배정 확정, 거절이면 이유와 함께 돌려줌
    CommandResult dispatch(RobotEntity robot, DeliveryEntity delivery);
}