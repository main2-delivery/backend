package com.main2.delivery.delivery.weather;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 관리자 화면용 날씨 상태 (#127)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WeatherStatusResponse {
    private String weather;               // 지금 적용 중 CLEAR / RAIN / SNOW / STORM
    private boolean auto;                 // true: 기상청 실황을 따름 / false: 관리자가 고른 값
    private String observed;              // 마지막으로 받은 실제 날씨 (못 받았으면 null)
    private LocalDateTime observedAt;     // 그걸 받은 시각 (한국 시간)

    public static WeatherStatusResponse from(WeatherSettings settings) {
        Weather observed = settings.observed();
        return WeatherStatusResponse.builder()
                .weather(settings.current().name())
                .auto(settings.isAuto())
                .observed(observed == null ? null : observed.name())
                .observedAt(settings.observedAt())
                .build();
    }
}
