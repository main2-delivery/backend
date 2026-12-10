package com.main2.delivery.delivery.dispatch;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.core.entity.DeliveryEntity;
import com.main2.delivery.core.entity.DeliveryStatus;
import com.main2.delivery.core.entity.RobotEntity;
import com.main2.delivery.core.entity.RobotStatus;
import com.main2.delivery.delivery.repository.DeliveryRepository;
import com.main2.delivery.delivery.repository.RobotRepository;
import com.main2.delivery.delivery.service.DeliveryService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 배차: 일정 주기로 대기열(오래 기다린 순)에 대기 로봇을 붙인다
// 로봇을 고르는 방법은 DispatchStrategy에 맡김, 실제 배정은 DeliveryService.assign (수동 API와 같은 길)
// 대기 로봇이 없으면 배달은 WAITING으로 남고, 로봇이 돌아오면 다음 주기에 배정됨
// 관제 화면에서 로봇 종류를 정하면 그 종류의 로봇만 후보 (DispatchSettings, #109)
@Slf4j 
@Component 
@RequiredArgsConstructor 
public class DispatchScheduler {

    private final DeliveryRepository deliveryRepository;
    private final RobotRepository robotRepository;
    private final DispatchStrategy dispatchStrategy;
    private final DeliveryService deliveryService;
    private final DispatchSettings dispatchSettings;

    @Scheduled(fixedDelayString = "${ddip.delivery.dispatch-interval-ms}")
    public void dispatch() {
        List<DeliveryEntity> waiting = deliveryRepository.findByStatusOrderByCreatedAtAsc(DeliveryStatus.WAITING);
        if(waiting.isEmpty()){
            return;
        }
        // 이번 주기에 쓸 수 있는 로봇 목록. 배정할 때마다 빼서 한 로봇을 두 번 고르지 않게
        // 관제에서 고른 종류만 남김 (전체면 다 남음)
        List<RobotEntity> idleRobots = new ArrayList<>();
        for (RobotEntity robot : robotRepository.findByStatus(RobotStatus.IDLE)) {
            if (dispatchSettings.allows(robot)) {
                idleRobots.add(robot);
            }
        }

        for (DeliveryEntity delivery : waiting){
            if(idleRobots.isEmpty()){
                log.debug("대기 로봇 없음, 배차 대기 {}건", waiting.size());
                return;
            }
            Optional<RobotEntity> chosen = dispatchStrategy.choose(delivery, idleRobots);
            if(chosen.isEmpty()){
                continue;
            }
            RobotEntity robot = chosen.get();
            idleRobots.remove(robot);

            Long orderId = delivery.getOrder().getId();
            try{
                deliveryService.assign(orderId, robot.getId());
                log.info("배차 완료 orderId={} robotId={}", orderId, robot.getId());
            } catch (ObjectOptimisticLockingFailureException | BusinessException e) {
                // 수동 API 등이 먼저 같은 배달로봇을 잡음, 다음 주기에 남은 것으로 다시 시도
                log.warn("배차 충돌, 다음 주기에 재시도 orderId={} robotId={} : {}", orderId, robot.getId(), e.getMessage());
            }
        }
    }
}