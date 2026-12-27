package com.main2.delivery.delivery.dispatch;

import java.util.ArrayList;
import java.util.List;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DeliveryStatus;
import com.main2.delivery.core.entity.RejectReason;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.entity.RobotStatus;
import com.main2.delivery.delivery.repository.DeliveryRepository;
import com.main2.delivery.delivery.repository.RobotRepository;
import com.main2.delivery.delivery.robot.CommandResult;
import com.main2.delivery.delivery.robot.RobotBattery;
import com.main2.delivery.delivery.robot.RobotCommander;
import com.main2.delivery.delivery.service.DeliveryService;
import com.main2.delivery.delivery.service.DispatchAttemptService;
import com.main2.delivery.delivery.service.RobotService;
import com.main2.delivery.delivery.weather.WeatherSettings;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 배차: 일정 주기로 대기열(오래 기다린 순)에 대기 로봇을 붙인다
// 한 주기 안에서 회차를 돈다 (#111): 짝 만들기 → 로봇에 명령 → 거절된 배달만 다음 회차에 다시
//   고장(FAULT)   → 로봇을 MAINTENANCE로 + 이번 주기 후보에서 뺌
//   배터리 부족 등 → 그 배달-로봇 짝만 잠깐 제외 (DispatchExclusions)
// 시도마다 dispatch_attempt에 기록 + 관제 화면 SSE로 전송 (DispatchAttemptService)
// 회차 루프는 알고리즘 바깥 → 배차 방식은 DispatchStrategyRouter가 설정값으로 고름 (#39)
// 폭우·폭설이면 새 배차를 하지 않음. 배차 대기 배달은 그대로 두었다가 날씨가 바뀌면 다음 주기에 (#127)
@Slf4j
@Component
@RequiredArgsConstructor
public class DispatchScheduler {

    private static final int MAX_ROUNDS = 5; // 한 주기 최대 회차 (끝없이 돌지 않게)

    private final DeliveryRepository deliveryRepository;
    private final RobotRepository robotRepository;
    private final DispatchStrategyRouter dispatchStrategyRouter;
    private final DeliveryService deliveryService;
    private final DispatchExclusions dispatchExclusions;
    private final RobotCommander robotCommander;
    private final DispatchAttemptService dispatchAttemptService;
    private final RobotService robotService;
    private final WeatherSettings weatherSettings;
    private final RobotBattery robotBattery;

    @Scheduled(fixedDelayString = "${ddip.delivery.dispatch-interval-ms}")
    public void dispatch() {
        List<DeliveryEntity> pending = new ArrayList<>(
                deliveryRepository.findByStatusOrderByCreatedAtAsc(DeliveryStatus.WAITING));
        if (pending.isEmpty()) {
            return;
        }
        if (weatherSettings.current().haltsDispatch()) {
            log.debug("운행 중지 날씨({}), 배차 대기 {}건", weatherSettings.current(), pending.size());
            return;
        }
        dispatchExclusions.clearExpired();

        // 이번 주기에 쓸 수 있는 로봇 목록. 배정·고장 때마다 빼서 한 로봇을 두 번 고르지 않게
        // 대기 로봇 + 거점에서 충전 중인데 배터리가 충분한 로봇 (DUDU-137, 항상 복귀일 때)
        List<RobotEntity> idleRobots = new ArrayList<>(robotRepository.findByStatus(RobotStatus.IDLE));
        for (RobotEntity charging : robotRepository.findByStatus(RobotStatus.CHARGING)) {
            if (robotBattery.dispatchableWhileCharging(charging)) {
                idleRobots.add(charging);
            }
        }

        for (int round = 1; round <= MAX_ROUNDS; round++) {
            if (pending.isEmpty()) {
                return;
            }
            if (idleRobots.isEmpty()) {
                log.debug("대기 로봇 없음, 배차 대기 {}건", pending.size());
                return;
            }
            DispatchPlan plan = dispatchStrategyRouter.match(pending, idleRobots, dispatchExclusions);
            List<DispatchPair> pairs = plan.pairs();
            if (pairs.isEmpty()) {
                log.debug("보낼 수 있는 짝 없음(전부 제외됨), 배차 대기 {}건", pending.size());
                return;
            }
            for (DispatchPair pair : pairs) {
                tryPair(pair, round, pending, idleRobots, plan.method());
            }
        }
        if (!pending.isEmpty()) {
            log.info("회차 한도({}) 도달, 남은 {}건은 다음 주기에", MAX_ROUNDS, pending.size());
        }
    }

    // 짝 하나에 명령을 보내고 결과대로 처리
    private void tryPair(DispatchPair pair, int round, List<DeliveryEntity> pending, List<RobotEntity> idleRobots,
            DispatchMethod method) {
        DeliveryEntity delivery = pair.delivery();
        RobotEntity robot = pair.robot();
        Long orderId = delivery.getOrder().getId();

        CommandResult command = robotCommander.dispatch(robot, delivery);

        if (command.accepted()) {
            // 이 로봇·배달은 이번 주기에서 끝. 배정이 실패해도 다음 주기에 다시 잡힘
            idleRobots.remove(robot);
            pending.remove(delivery);
            try {
                deliveryService.assign(orderId, robot.getId());
                // 배정이 커밋된 뒤에 "수락"을 기록 → 이력에 수락이 있으면 실제로 배정된 것
                dispatchAttemptService.record(delivery, robot, round, command, pair.distanceM(), method.name());
                dispatchExclusions.forget(delivery.getId());
                log.info("배차 완료({}) {}회차 orderId={} robot={}", method, round, orderId, robot.getName());
            } catch (ObjectOptimisticLockingFailureException | BusinessException e) {
                // 수동 API 등이 먼저 같은 배달·로봇을 잡음, 다음 주기에 다시 시도
                log.warn("배차 충돌, 다음 주기에 재시도 orderId={} robotId={} : {}", orderId, robot.getId(), e.getMessage());
            }
            return;
        }

        // 거절: 기록부터 (관제 화면에 "띱-01 고장 거절"이 바로 뜸)
        dispatchAttemptService.record(delivery, robot, round, command, pair.distanceM(), method.name());

        if (command.reason() == RejectReason.FAULT) {
            idleRobots.remove(robot);
            try {
                robotService.breakDown(robot.getId());
            } catch (BusinessException e) {
                log.warn("고장 처리 실패 robotId={} : {}", robot.getId(), e.getMessage());
            }
            log.warn("배차 거절(고장) {}회차 orderId={} robot={} → 다음 회차에 다른 로봇", round, orderId, robot.getName());
            return;
        }

        // 배터리 부족·무응답: 이 배달에만 안 맞음 → 짝만 제외, 로봇은 다른 배달 후보로 남김
        dispatchExclusions.excludePair(delivery.getId(), robot.getId());
        log.warn("배차 거절({}) {}회차 orderId={} robot={} → 다음 회차에 다른 로봇",
                command.reason(), round, orderId, robot.getName());
    }
}