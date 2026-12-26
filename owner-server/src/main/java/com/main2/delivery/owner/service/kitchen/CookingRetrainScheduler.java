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
    private final StoreCookingLearningService storeLearningService;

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

    // 매장별 학습 (DUDU-116): 매장마다 마지막 매장 학습 이후 직접 접수·완료가 30건 이상이면 그 매장만 학습
    // 시연 때 30번째 완료 뒤 오래 기다리지 않게 공통 재학습보다 자주 확인 (기본 15초)
    @Scheduled(fixedDelayString = "${ddip.kitchen.store-retrain.check-interval:15s}",
            initialDelayString = "${ddip.kitchen.store-retrain.check-interval:15s}")
    public void checkStores() {
        for (CookingDataSource source : CookingDataSource.values()) {
            try {
                for (Long storeId : storeLearningService.candidates(source)) {
                    try {
                        storeLearningService.retrainIfDue(storeId, source);
                    } catch (RuntimeException e) {
                        log.warn("매장 자동 학습 실패 store={} source={} : {}", storeId, source, e.getMessage());
                    }
                }
            } catch (RuntimeException e) {
                log.warn("매장 학습 대상 조회 실패 source={} : {}", source, e.getMessage());
            }
        }
    }
}
