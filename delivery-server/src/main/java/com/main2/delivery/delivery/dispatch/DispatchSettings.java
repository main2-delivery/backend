package com.main2.delivery.delivery.dispatch;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.entity.RobotType;

// 배차 설정 (#109 로봇 종류, #39 배차 방식). 관제 화면(DUDU-53)에서 바꿈
// null = 종류 상관없이 전체. 서버 메모리라 재시작하면 전체로 돌아감
@Component
public class DispatchSettings {

    // 배차 스케줄러 스레드와 API 요청 스레드가 같이 봐서 volatile (바꾼 값이 바로 보이게)
    private volatile RobotType robotType;

    // 배차 방식 (#39). 시작값은 yml(DISPATCH_STRATEGY), 실행 중엔 API로 바꿈
    private volatile DispatchMethod method;

    public DispatchSettings(@Value("${ddip.delivery.dispatch-strategy:NEAREST}") DispatchMethod method) {
        this.method = method;
    }

    public DispatchMethod getMethod() {
        return method;
    }

    public void setMethod(DispatchMethod method) {
        this.method = method;
    }

    public RobotType getRobotType() {
        return robotType;
    }

    public void setRobotType(RobotType robotType) {
        this.robotType = robotType;
    }

    // 이 로봇이 지금 배차 대상 종류인지
    public boolean allows(RobotEntity robot) {
        return robotType == null || robot.getType() == robotType;
    }
}