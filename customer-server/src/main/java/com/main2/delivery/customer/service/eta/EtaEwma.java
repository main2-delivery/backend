package com.main2.delivery.customer.service.eta;

// 도착 예측 보정값 계산 (EWMA, DUDU-41)
// 새 보정값 = α·이번 관측 + (1-α)·이전 보정값  → 최근 배달일수록 더 반영, 오래된 배달은 점점 잊음
// 관측 = 실제 걸린 시간 ÷ 예측 시간 (1.3 = 예측보다 30% 더 걸림)
public final class EtaEwma {

    public static final double DEFAULT_FACTOR = 1.0;
    public static final double MIN_FACTOR = 0.5;   // 관측이 이 범위를 벗어나면 잘라냄 (GPS 튐·수동 처리 같은 이상치)
    public static final double MAX_FACTOR = 3.0;

    private EtaEwma() {
    }

    public static double next(double previous, double observed, double alpha) {
        double clamped = Math.max(MIN_FACTOR, Math.min(MAX_FACTOR, observed));
        return alpha * clamped + (1 - alpha) * previous;
    }
}