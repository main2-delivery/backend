package com.main2.delivery.delivery.dispatch;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

// 거절된 "배달-로봇" 짝 제외 목록 (#111)
// 배터리 부족·무응답은 로봇 고장이 아니라 "이 배달엔 안 맞음" → 그 짝만 잠깐 빼고, 다른 배달엔 그 로봇을 보낼 수 있음
// 고장(FAULT)은 여기 안 넣음: 로봇을 MAINTENANCE로 바꿔서 애초에 대기 로봇 목록에 안 들어옴
// 주기가 바뀌어도 기억해야 해서(안 그러면 2초마다 같은 거절이 반복됨) 스케줄러 안 지역변수가 아니라 빈으로 둠
@Component
public class DispatchExclusions {

    private static final long EXCLUDE_SECONDS = 60; // 1분 지나면 다시 시도 (그사이 충전됐을 수 있음)

    // 키 "배달id:로봇id" → 제외 끝나는 시각
    // 배차 스케줄러 스레드 하나만 만져서 HashMap으로 충분
    private final Map<String, Instant> excludedUntil = new HashMap<>();

    public void excludePair(Long deliveryId, Long robotId) {
        excludedUntil.put(key(deliveryId, robotId), Instant.now().plusSeconds(EXCLUDE_SECONDS));
    }

    public boolean isExcluded(Long deliveryId, Long robotId) {
        Instant until = excludedUntil.get(key(deliveryId, robotId));
        return until != null && until.isAfter(Instant.now());
    }

    // 배정이 끝난 배달은 더 기억할 필요 없음
    public void forget(Long deliveryId) {
        String prefix = deliveryId + ":";
        excludedUntil.entrySet().removeIf(entry -> entry.getKey().startsWith(prefix));
    }

    // 주기 시작할 때 시간이 지난 것 정리 (안 그러면 계속 쌓임)
    public void clearExpired() {
        Instant now = Instant.now();
        excludedUntil.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
    }

    private String key(Long deliveryId, Long robotId) {
        return deliveryId + ":" + robotId;
    }
}