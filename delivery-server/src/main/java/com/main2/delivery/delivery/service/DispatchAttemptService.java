package com.main2.delivery.delivery.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DispatchAttemptEntity;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.delivery.dto.DispatchAttemptResponse;
import com.main2.delivery.delivery.repository.DispatchAttemptRepository;
import com.main2.delivery.delivery.robot.CommandResult;
import com.main2.delivery.delivery.weather.WeatherSettings;

import lombok.RequiredArgsConstructor;

// 배차 시도 기록·조회 (#111)
@Service
@RequiredArgsConstructor
public class DispatchAttemptService {

    private final DispatchAttemptRepository dispatchAttemptRepository;
    private final DispatchStreamService dispatchStreamService;
    private final WeatherSettings weatherSettings;

    // 시도 한 번 기록 → 관제 화면으로 실시간 전송. 배차 방식도 같이 (#39)
    // 당시 배터리·날씨도 같이 남김 → 학습 배차의 입력 (#128)
    // @Transactional을 안 붙임: save()가 자기 트랜잭션으로 바로 커밋한 뒤에 보내려고 (저장 안 된 걸 화면에 보내지 않게)
    public DispatchAttemptResponse record(DeliveryEntity delivery, RobotEntity robot, int roundNo,
            CommandResult command, int distanceM, String dispatchMethod) {
        DispatchAttemptEntity saved = dispatchAttemptRepository.save(DispatchAttemptEntity.of(
                delivery, robot, roundNo, command.result(), command.reason(), distanceM, dispatchMethod,
                weatherSettings.current().name(), LocalDateTime.now()));
        DispatchAttemptResponse response = DispatchAttemptResponse.from(saved);
        dispatchStreamService.broadcast(response);
        return response;
    }

    // 주문 하나의 배차 시도 목록 (시도한 순서대로)
    @Transactional(readOnly = true)
    public List<DispatchAttemptResponse> getAttempts(Long orderId) {
        return dispatchAttemptRepository.findByOrderIdOrderByIdAsc(orderId).stream()
                .map(attempt -> DispatchAttemptResponse.from(attempt))
                .toList();
    }
}