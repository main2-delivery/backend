package com.main2.delivery.customer.repository.store;

import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Component;

// 메뉴판 캐시 켜기/끄기 스위치 (DUDU-63 후속: 캐시 효과를 한 그래프로 비교하는 측정용)
// 기본은 항상 켜짐 → 평소·배포 동작은 그대로. 끄는 API는 부하 테스트 설정(ddip.loadtest.enabled)에서만 생김
// 꺼지면 캐시를 읽지도 저장하지도 않음 → 캐시를 넣기 전과 같은 경로(매번 DB 조회)
@Component
public class MenuBoardCacheSwitch {

    private final AtomicBoolean enabled = new AtomicBoolean(true);   // 요청 스레드 여러 개가 동시에 읽음

    public boolean isEnabled() {
        return enabled.get();
    }

    public void set(boolean on) {
        enabled.set(on);
    }
}
