package com.main2.delivery.owner.service.kitchen;

import java.time.Duration;
import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingPredictionEntity;
import com.main2.delivery.core.entity.CookingRequestMode;

// 자동 접수·자동 거절 예약 규칙 (DUDU-118·119). 팝업을 정해진 시간만큼 보여 준 뒤 서버가 처리
//   자동 접수 모드·바쁨 모드 + AUTO_ELIGIBLE → 5초 뒤 접수
//   바쁨 모드 + RESTRICTED(주문 폭주)       → 10초 뒤 거절 (바쁠 땐 점주가 누를 겨를이 없어서)
//   자동 접수 모드 REVIEW(60분 초과)·기본 모드·이미 접수·점주가 멈춤(auto-hold) → 예약 없음
// 대기 시간은 실제 시간(배속 무관): 점주가 읽고 판단할 시간이라서
@Component
public class AutoAction {

    public enum Kind { ACCEPT, REJECT }

    // at: 처리 예정 시각(예측 시각 + 대기). DB에 따로 저장하지 않음 → 새로고침해도 예측 기록으로 같은 시각
    public record Plan(Kind kind, LocalDateTime at, Duration delay, int minutes) {
    }

    private final Duration acceptDelay;
    private final Duration rejectDelay;

    public AutoAction(@Value("${ddip.kitchen.auto-accept-delay:5s}") Duration acceptDelay,
            @Value("${ddip.kitchen.auto-reject-delay:10s}") Duration rejectDelay) {
        this.acceptDelay = acceptDelay;
        this.rejectDelay = rejectDelay;
    }

    // 예약할 처리. 대상이 아니면 null
    public Plan plan(CookingPredictionEntity prediction) {
        Kind kind = kindOf(prediction);
        if (kind == null || prediction.getPredictedAt() == null) {
            return null;
        }
        Duration delay = kind == Kind.ACCEPT ? acceptDelay : rejectDelay;
        return new Plan(kind, prediction.getPredictedAt().plus(delay), delay, prediction.getDisplayMinutes());
    }

    public static Kind kindOf(CookingPredictionEntity p) {
        if (p == null || p.isAccepted() || p.isAutoHeld() || p.getDisplayMinutes() == null) {
            return null;
        }
        CookingRequestMode mode = p.getRequestMode();
        if ((mode == CookingRequestMode.AUTO || mode == CookingRequestMode.BUSY) && p.getDecision() == CookingDecision.AUTO_ELIGIBLE) {
            return Kind.ACCEPT;
        }
        if (mode == CookingRequestMode.BUSY && p.getDecision() == CookingDecision.RESTRICTED) {
            return Kind.REJECT;
        }
        return null;
    }
}
