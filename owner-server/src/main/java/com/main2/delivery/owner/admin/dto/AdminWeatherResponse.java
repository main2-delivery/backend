package com.main2.delivery.owner.admin.dto;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 관제 화면 날씨 카드 (#127). 배달 서버 WeatherStatusResponse를 그대로 받아 넘김
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminWeatherResponse {
    private String weather;               // 지금 적용 중 CLEAR / RAIN / SNOW / STORM
    private boolean auto;                 // true: 기상청 실황을 따름 / false: 관리자가 고른 값
    private String observed;              // 마지막으로 받은 실제 날씨 (못 받았으면 null)
    private LocalDateTime observedAt;     // 그걸 받은 시각 (한국 시간)
}
