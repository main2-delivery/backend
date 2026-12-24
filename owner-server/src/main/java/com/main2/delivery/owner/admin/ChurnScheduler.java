package com.main2.delivery.owner.admin;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.main2.delivery.common.exception.BusinessException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// 이탈 예측 매일 자동 실행 (DUDU-130). 기본 07시 (서버 운영 시간 08:50~18:30 밖이면 서버가 꺼져 있어서 안 돎
// → 운영 시간 안으로 바꾸려면 CHURN_CRON). 끄려면 CHURN_SCHEDULE_ENABLED=false
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "ddip.churn.schedule-enabled", havingValue = "true", matchIfMissing = true)
public class ChurnScheduler {

    private final ChurnService churnService;

    @Scheduled(cron = "${ddip.churn.cron:0 0 7 * * *}", zone = "Asia/Seoul")
    public void run() {
        try {
            churnService.run("SCHEDULED");
        } catch (BusinessException e) {
            // ml-python 꺼짐·데이터 부족 → 다음 날 다시. 관리자 화면은 마지막 결과를 보여 줌
            log.warn("이탈 예측 자동 실행 건너뜀 : {}", e.getMessage());
        }
    }
}
