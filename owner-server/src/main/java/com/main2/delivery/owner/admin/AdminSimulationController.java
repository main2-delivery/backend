package com.main2.delivery.owner.admin;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.log.AuditLog;
import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.dto.simulation.SimulationSpeedRequestDto;
import com.main2.delivery.owner.dto.simulation.SimulationSpeedResponseDto;
import com.main2.delivery.owner.service.simulation.SimulationSpeedService;

import lombok.RequiredArgsConstructor;

// 관리자 시연 배속 (DUDU-58). /api/owner/admin/** 라 관리자만 (AdminAccessInterceptor)
@RestController
@RequestMapping("/api/owner/admin")
@RequiredArgsConstructor
public class AdminSimulationController {

    private final SimulationSpeedService simulationSpeedService;

    @GetMapping("/simulation/speed")
    public ApiResponse<SimulationSpeedResponseDto> get() {
        return ApiResponse.ok(simulationSpeedService.get());
    }

    // { "speed": 20 } (1~60). 조리 중인 주문이 있으면 409. 누가 언제 바꿨는지 감사 로그
    @PutMapping("/simulation/speed")
    @AuditLog(action = "SIMULATION_SPEED_CHANGE", targetType = "SIMULATION", detail = "#request")
    public ApiResponse<SimulationSpeedResponseDto> change(@RequestBody SimulationSpeedRequestDto request) {
        return ApiResponse.ok(simulationSpeedService.change(request.getSpeed()));
    }
}
