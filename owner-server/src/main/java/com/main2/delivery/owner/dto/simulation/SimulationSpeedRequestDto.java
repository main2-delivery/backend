package com.main2.delivery.owner.dto.simulation;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// 시연 배속 변경 요청 (관리자): { "speed": 20 }
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SimulationSpeedRequestDto {
    private Double speed;
}
