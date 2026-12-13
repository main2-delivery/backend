package com.main2.delivery.delivery.dto;

import java.math.BigDecimal;

import com.main2.delivery.core.entity.RobotEntity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 로봇 목록·상태 (관제·디버그용, GET /api/delivery/robots)
@Getter 
@Builder 
@NoArgsConstructor 
@AllArgsConstructor 
public class RobotResponse {
    private Long robotId;
    private String name;
    private String type;        // SIDEWALK / ROAD
    private String status;
    private BigDecimal lat;
    private BigDecimal lng;
    private int battery;

    public static RobotResponse from(RobotEntity robot){
        return RobotResponse.builder()
                .robotId(robot.getId())
                .name(robot.getName())
                .type(robot.getType().name())
                .status(robot.getStatus().name())
                .lat(robot.getLat())
                .lng(robot.getLng())
                .battery(robot.getBattery())
                .build();
    }
}