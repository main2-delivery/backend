package com.main2.delivery.owner.admin.dto;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 관제 지도 첫 화면용 로봇 목록 (#53). 이후 움직임은 실시간(SSE, B2)으로 받음
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminRobotResponse {
    private Long robotId;
    private String name;
    private String type;      // SIDEWALK / ROAD
    private String status;    // IDLE / DELIVERING / MAINTENANCE
    private BigDecimal lat;
    private BigDecimal lng;
    private int battery;
}
