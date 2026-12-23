package com.main2.delivery.owner.service.kitchen;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.OrderStatus;
import com.main2.delivery.owner.repository.kitchen.CookingPredictionRepository;

import lombok.extern.slf4j.Slf4j;

// 서버 재시작(배포 포함) 후 자동 접수·거절 예약 복구 (DUDU-116)
//   예약은 메모리에만 있어서 재시작하면 사라짐 → 켜질 때 접수 대기 주문의 저장된 예측으로 다시 계산
//   예정 시각 전 → 그 시각에 / 지났지만 limit 이내 → 바로 / limit 넘음 → 자동 처리 안 하고 점주에게 넘김
//   실행 때 NewOrderCookingFlow.run 이 상태·모드·멈춤을 다시 확인 (수동 접수와 겹쳐도 주문 version 으로 한쪽만 성공)
// limit 기본 3분: 배포 스크립트가 서버가 뜰 때까지 최대 3분 기다림
@Slf4j
@Component
public class AutoActionRecovery {

    public record Result(int scheduled, int immediate, int handedOver) {
    }

    private final CookingPredictionRepository predictions;
    private final AutoAction autoAction;
    private final NewOrderCookingFlow flow;
    private final Duration limit;

    public AutoActionRecovery(CookingPredictionRepository predictions, AutoAction autoAction, NewOrderCookingFlow flow,
            @Value("${ddip.kitchen.auto-recover-limit:3m}") Duration limit) {
        this.predictions = predictions;
        this.autoAction = autoAction;
        this.flow = flow;
        this.limit = limit;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStart() {
        Result r = recover(LocalDateTime.now());
        log.info("자동 처리 예약 복구: 다시 예약 {}건, 바로 실행 {}건, 점주 확인 {}건", r.scheduled(), r.immediate(), r.handedOver());
    }

    Result recover(LocalDateTime now) {
        int scheduled = 0;
        int immediate = 0;
        int handedOver = 0;
        for (CookingPredictionEntity p : predictions.waiting(OrderStatus.PENDING)) {
            try {
                AutoAction.Plan plan = autoAction.plan(p);
                if (plan == null) {
                    continue;
                }
                if (plan.at().isAfter(now)) {
                    flow.schedule(p.getOrderId(), p.getStoreId(), plan.kind(), plan.at().atZone(ZoneId.systemDefault()).toInstant());
                    scheduled++;
                } else if (!plan.at().plus(limit).isBefore(now)) {
                    flow.schedule(p.getOrderId(), p.getStoreId(), plan.kind(), now.atZone(ZoneId.systemDefault()).toInstant());
                    immediate++;
                } else {
                    flow.handOver(p.getOrderId(), p.getStoreId());
                    handedOver++;
                    log.info("자동 {} 예약이 {} 넘게 지나 점주 확인으로 넘김 orderId={}", plan.kind(), limit, p.getOrderId());
                }
            } catch (RuntimeException e) {
                log.warn("자동 처리 예약 복구 실패 orderId={} : {}", p.getOrderId(), e.toString());
            }
        }
        return new Result(scheduled, immediate, handedOver);
    }
}
