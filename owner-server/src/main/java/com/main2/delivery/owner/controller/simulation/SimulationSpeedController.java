package com.main2.delivery.owner.controller.simulation;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.dto.simulation.SimulationSpeedResponseDto;
import com.main2.delivery.owner.service.simulation.SimulationSpeedService;

import lombok.RequiredArgsConstructor;

// 시연 배속 조회 (점주 로그인, DUDU-58): 점주 웹 "×20 시연 중" 표시 + 남은 조리 시간을 가상 시간으로 보여 줄 때
// 바꾸기는 관리자만 (AdminSimulationController)
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner")
public class SimulationSpeedController {

    private final SimulationSpeedService simulationSpeedService;

    @GetMapping("/simulation/speed")
    public ApiResponse<SimulationSpeedResponseDto> get() {
        return ApiResponse.ok(simulationSpeedService.get());
    }
}
