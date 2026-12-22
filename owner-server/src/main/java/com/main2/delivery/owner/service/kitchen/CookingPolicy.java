package com.main2.delivery.owner.service.kitchen;

import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingRequestMode;

// 추천 시간·자동 처리 판정 (DUDU-118·119). ml-python 예측이든 가게 통계든 서버가 이 규칙으로 정함
//   기본 모드     : P50 을 5분 단위로 반올림(5~60분) → MANUAL (점주가 직접)
//   자동 접수 모드: P50 반올림 ≤ 60 → AUTO_ELIGIBLE(자동 접수), 60 초과 → REVIEW(점주가 직접, 화면 60분)
//   바쁨 모드     : P75 를 5분 단위로 올림(최소 5분). P75 ≤ 60 이고 조리 중 10건 미만 → AUTO_ELIGIBLE,
//                   그 외(주문 폭주) → RESTRICTED(자동 거절)
public final class CookingPolicy {

    static final int STEP = 5;
    static final int MINIMUM = 5;
    static final int DISPLAY_MAX = 60;
    static final double AUTO_LIMIT = 60;
    static final int CONCURRENT_LIMIT = 10;

    private CookingPolicy() {
    }

    public static Result decide(CookingRequestMode mode, int cookingOrderCount, double p50, double p75) {
        if (mode == CookingRequestMode.BUSY) {
            boolean rush = cookingOrderCount >= CONCURRENT_LIMIT || p75 > AUTO_LIMIT;
            int minutes = Math.min(DISPLAY_MAX, Math.max(MINIMUM, (int) Math.ceil(p75 / STEP) * STEP));
            return new Result(rush ? CookingDecision.RESTRICTED : CookingDecision.AUTO_ELIGIBLE, minutes);
        }
        int rounded = Math.max(MINIMUM, (int) Math.floor(p50 / STEP + 0.5) * STEP);
        int minutes = Math.min(DISPLAY_MAX, rounded);
        if (mode == CookingRequestMode.AUTO) {
            return new Result(rounded > DISPLAY_MAX ? CookingDecision.REVIEW : CookingDecision.AUTO_ELIGIBLE, minutes);
        }
        return new Result(CookingDecision.MANUAL, minutes);
    }

    public record Result(CookingDecision decision, int displayMinutes) {
    }
}
