package com.main2.delivery.owner.service.kitchen;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.CookingDataSource;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 자동 재학습 (DUDU-116 노트북 07): 1분마다 source 별로 새 완료가 30건 이상 쌓였는지 보고 재학습
// 끄려면 ddip.kitchen.retrain.enabled=false. 실패(ml-python 꺼짐 등)는 로그만 남기고 다음 확인 때 다시
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.kitchen.retrain.enabled", havingValue = "true", matchIfMissing = true)
public class CookingRetrainScheduler {

    private final CookingRetrainService cookingRetrainService;

    @Scheduled(fixedDelayString = "${ddip.kitchen.retrain.check-interval:60s}", initialDelayString = "${ddip.kitchen.retrain.check-interval:60s}")
    public void check() {
        for (CookingDataSource source : CookingDataSource.values()) {
            try {
                cookingRetrainService.retrainIfDue(source);
            } catch (RuntimeException e) {
                log.warn("자동 재학습 실패 source={} : {}", source, e.getMessage());
            }
        }
    }
}
