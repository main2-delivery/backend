package com.main2.delivery.delivery.dispatch;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// 배차 설정 (#39 배차 방식). 관제 화면(DUDU-53)에서 바꿈. 서버 메모리라 재시작하면 yml 값으로 돌아감
// 로봇 종류 필터(#109)는 차도 로봇이 없어져서 뺌 (#129)
@Component
public class DispatchSettings {

    // 배차 방식 (#39). 배차 스케줄러 스레드와 API 요청 스레드가 같이 봐서 volatile (바꾼 값이 바로 보이게)
    // 시작값은 yml(DISPATCH_STRATEGY), 실행 중엔 API로 바꿈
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
}