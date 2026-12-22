package com.main2.delivery.delivery.weather;

import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// 지금 날씨 (#127). 두 가지 모드
//   자동: 기상청 실황(KmaWeatherScheduler)을 따름. 키가 없거나 아직 못 받았으면 시작값
//   수동: 관리자가 관제 화면에서 고른 값 (시연용 덮어쓰기). "실제 날씨"를 누르면 다시 자동
// DispatchSettings와 같은 방식: 배달 서버 메모리, 재시작하면 yml 값(WEATHER, 기본 맑음 + 자동)으로 돌아감
// 배달 서버가 여러 대가 되면 Redis 저장 + Pub/Sub로 (InternalAdminController 주석과 같은 이유)
@Component
public class WeatherSettings {

    // 이동 시뮬레이터·배차 스케줄러·기상청 스케줄러 스레드와 API 요청 스레드가 같이 봐서 volatile
    // 값을 바꾸는 메서드는 synchronized: "자동인지 확인하고 바꾸기"가 관리자 변경과 섞이지 않게
    private volatile Weather current;
    private volatile boolean auto = true;
    private volatile Weather observed;          // 마지막으로 받은 실제 날씨 (못 받았으면 null)
    private volatile LocalDateTime observedAt;

    public WeatherSettings(@Value("${ddip.delivery.weather:CLEAR}") Weather initial) {
        this.current = initial;
    }

    public Weather current() {
        return current;
    }

    public boolean isAuto() {
        return auto;
    }

    public Weather observed() {
        return observed;
    }

    public LocalDateTime observedAt() {
        return observedAt;
    }

    // 관리자가 날씨를 직접 고름 → 수동 (기상청 값이 와도 안 바뀜)
    public synchronized void change(Weather weather) {
        this.auto = false;
        this.current = weather;
    }

    // 관리자가 "실제 날씨"를 고름 → 자동. 받아 둔 실황이 있으면 바로 반영
    public synchronized void useObserved() {
        this.auto = true;
        if (observed != null) {
            this.current = observed;
        }
    }

    // 기상청 실황 수신. 자동이면 지금 날씨로
    public synchronized void observe(Weather weather, LocalDateTime at) {
        this.observed = weather;
        this.observedAt = at;
        if (auto) {
            this.current = weather;
        }
    }
}
