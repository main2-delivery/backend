package com.main2.delivery.owner.service.kitchen;

import com.main2.delivery.core.entity.CookingDecision;
import com.main2.delivery.core.entity.CookingRequestMode;

// 추천 시간·자동 처리 판정 (DUDU-118·119·116). ml-python 예측이든 가게 통계든 서버가 이 규칙으로 정함
//   추천 시간: 세 모드 모두 P50 을 5분 단위로 반올림(5~60분) → 조리 중 주문이 늘면 같은 식으로 올라감
//   기본 모드     : MANUAL (점주가 직접)
//   자동 접수 모드: 조리 중 10건 미만이고 60분 이하 → AUTO_ELIGIBLE(자동 접수), 그 외 → REVIEW(점주가 선택)
//   바쁨 모드     : 조리 중 10건 미만이고 60분 이하 → AUTO_ELIGIBLE(자동 접수), 그 외 → RESTRICTED(자동 거절)
public final class CookingPolicy {

    static final int STEP = 5;
    static final int MINIMUM = 5;
    static final int DISPLAY_MAX = 60;
    static final double AUTO_LIMIT = 60;
    static final int CONCURRENT_LIMIT = 10;

    private CookingPolicy() {
    }

    public static Result decide(CookingRequestMode mode, int cookingOrderCount, double p50) {
        int rounded = Math.max(MINIMUM, (int) Math.floor(p50 / STEP + 0.5) * STEP);
        int minutes = Math.min(DISPLAY_MAX, rounded);
        boolean over = full(cookingOrderCount) || rounded > DISPLAY_MAX;
        return switch (mode) {
            case BUSY -> new Result(over ? CookingDecision.RESTRICTED : CookingDecision.AUTO_ELIGIBLE, minutes);
            case AUTO -> new Result(over ? CookingDecision.REVIEW : CookingDecision.AUTO_ELIGIBLE, minutes);
            default -> new Result(CookingDecision.MANUAL, minutes);
        };
    }

    // 주방이 꽉 참: 조리 중(접수·조리) 10건 이상. 자동 접수 실행 직전에도 다시 확인 (NewOrderCookingFlow.run)
    public static boolean full(int cookingOrderCount) {
        return cookingOrderCount >= CONCURRENT_LIMIT;
    }

    public record Result(CookingDecision decision, int displayMinutes) {
    }
}
