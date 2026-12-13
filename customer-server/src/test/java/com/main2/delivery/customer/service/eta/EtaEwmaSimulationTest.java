package com.main2.delivery.customer.service.eta;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 도착 예측 EWMA 보정 Before/After 시뮬레이션 (DUDU-41)
// 가정: 가게마다 직선 대비 실제 경로·신호 대기 비율이 다름 (1.0 ~ 1.9), 배달마다 ±12% 흔들림, 10%는 1~3분 추가 지연
// 예측(직선거리 ÷ 속도)은 5~15분. 같은 시드라 매번 같은 결과
class EtaEwmaSimulationTest {

    static final double[] TRUE_FACTOR = {1.0, 1.2, 1.4, 1.6, 1.9};   // 가게 5곳의 실제 비율
    static final int DELIVERIES = 60;       // 가게당 배달 수
    static final int WARM_UP = 10;          // 처음 10건은 학습 구간 (따로 집계)
    static final double[] ALPHAS = {0.1, 0.2, 0.3, 0.5, 0.8};

    @Test
    @DisplayName("가게별 EWMA 보정으로 도착 예측 오차가 줄어든다")
    void ewmaReducesEtaError() {
        System.out.println("\n===== 도착 예측 보정 시뮬레이션 (가게 5곳 × 60건) =====");
        Result raw = run(-1);
        System.out.println(raw.line("보정 없음 (직선거리 ÷ 속도)"));
        Result best = null;
        for (double alpha : ALPHAS) {
            Result r = run(alpha);
            System.out.println(r.line(String.format("EWMA α=%.1f", alpha)));
            if (alpha == 0.3) best = r;
        }
        System.out.printf("α=0.3: 평균 오차 %.0f초 → %.0f초 (%.0f%% 감소), 학습 후 %.0f초 → %.0f초%n",
                raw.mae, best.mae, (1 - best.mae / raw.mae) * 100, raw.maeAfterWarmUp, best.maeAfterWarmUp);

        assertThat(best.mae).isLessThan(raw.mae * 0.5);
    }

    // alpha < 0 이면 보정 없음
    private Result run(double alpha) {
        Random random = new Random(42);
        double errorSum = 0, errorAfterSum = 0;
        int count = 0, countAfter = 0;
        StringBuilder learned = new StringBuilder();

        for (double trueFactor : TRUE_FACTOR) {
            double factor = EtaEwma.DEFAULT_FACTOR;
            for (int i = 0; i < DELIVERIES; i++) {
                double predicted = 300 + random.nextDouble() * 600;                    // 5~15분
                double noise = Math.exp(random.nextGaussian() * 0.12);                 // ±12% 흔들림
                double delay = random.nextDouble() < 0.1 ? 60 + random.nextDouble() * 120 : 0;  // 10%는 1~3분 지연
                double actual = predicted * trueFactor * noise + delay;

                double shown = alpha < 0 ? predicted : predicted * factor;            // 고객이 본 예측
                double error = Math.abs(shown - actual);
                errorSum += error;
                count++;
                if (i >= WARM_UP) {
                    errorAfterSum += error;
                    countAfter++;
                }
                if (alpha >= 0) {
                    factor = EtaEwma.next(factor, actual / predicted, alpha);         // 배달 끝나면 학습
                }
            }
            learned.append(String.format("%.2f/%.2f ", trueFactor, factor));
        }
        return new Result(errorSum / count, errorAfterSum / countAfter, learned.toString().trim());
    }

    record Result(double mae, double maeAfterWarmUp, String learned) {
        String line(String label) {
            return String.format("%-26s | 평균 오차 %4.0f초 | 학습 후 %4.0f초 | 실제/학습 %s",
                    label, mae, maeAfterWarmUp, learned);
        }
    }
}