package com.main2.delivery.customer.service.deliveryfee;

// 동적 배달팁 계산식 (DUDU-62)
//   배율 = 1 + k × (수요 ÷ 공급 − 1), [min, max] 로 자름
//   배달팁 = 기본 배달팁 × 배율 → 100원 단위 반올림
//   공급(대기 로봇)이 0이면 상한 배율
// DB·시간을 모르는 순수 계산이라 단위 테스트로 검증
public class DeliveryFeePolicy {
    private final double k;                 // 수요/공급 차이를 얼마나 반영할지
    private final double minMultiplier;     // 하한 (예: 0.8)
    private final double maxMultiplier;     // 상한 (예: 1.5)

    public DeliveryFeePolicy(double k, double minMultiplier, double maxMultiplier){
        if(minMultiplier > 1.0 || maxMultiplier < 1.0 || k < 0){
            throw new IllegalArgumentException("배율은 min ≤ 1.0 ≤ max, k ≥ 0 이어야 함");
        }
        this.k = k;
        this.minMultiplier = minMultiplier;
        this.maxMultiplier = maxMultiplier;
    }
    
    public DeliveryFeeQuote calculate(int baseFee, int demand, int idleRobots){
        // 기본 배달팁이 0원(무료배달)이면 할증-할인 없음
        if(baseFee <= 0){
            return new DeliveryFeeQuote(baseFee, baseFee, 1.0, demand, idleRobots, SurgeLevel.NORMAL);
        }
        // 근처에 대기 로봇이 없음 -> 상한 (주문은 받되 배달 지연 안내)
        if(idleRobots <= 0){
            return new DeliveryFeeQuote(baseFee, roundTo100(baseFee * maxMultiplier), maxMultiplier, demand, idleRobots, SurgeLevel.NO_ROBOT);
        }
        double ratio = (double) demand / idleRobots;
        double multiplier = clamp(1 + k * (ratio - 1));
        int fee = roundTo100(baseFee * multiplier);
        return new DeliveryFeeQuote(baseFee, fee, multiplier, demand, idleRobots, levelOf(baseFee, fee));
    }

    private double clamp(double value){
        return Math.max(minMultiplier, Math.min(maxMultiplier, value));
    }

    // 3,375원 -> 3400원 반올림
    private int roundTo100(double fee){
        return (int) (Math.round(fee / 100.0) * 100);
    }

    // 반올림 뒤 금액으로 판단 (배율이 1.02여도 금액이 같으면 기본)
    private SurgeLevel levelOf(int baseFee, int fee){
        if(fee > baseFee) return SurgeLevel.SURGE;
        if(fee < baseFee) return SurgeLevel.DISCOUNT;
        return SurgeLevel.NORMAL;
    }
}
