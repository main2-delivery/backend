package com.main2.delivery.customer.service.deliveryfee;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 동적 배달팁 시뮬레이션 (DUDU-62 Before/After). 실제 계산식(DeliveryFeePolicy)을 그대로 씀
// 가정(실측 아님): 점심 피크 60분 동안 주문이 로봇 처리량의 약 2.4배로 몰림,
//                 배달팁이 오르면 일부는 주문을 미룸 (1.5배 → 40%), 미룬 사람의 70%는 20분 뒤 다시 주문
class DeliveryFeeSimulationTest {

    static final int ROBOTS = 5;
    static final int BASE_FEE = 3000;
    static final int ARRIVAL_END = 120;     // 새 손님은 0~120분 사이에만
    static final int MAX_MINUTES = 600;     // 대기열이 다 빠질 때까지
    static final double ELASTICITY = 0.8;   // 배율 1.5 → 주문 확률 1 - 0.8 × 0.5 = 60%
    static final double RETRY_RATE = 0.7;   // 미룬 사람 중 다시 주문하는 비율
    static final int RETRY_AFTER = 20;      // 몇 분 뒤에 다시 오는지
    static final int RUNS = 30;             // 난수 시드 30개 평균

    record Result(double avgWait, double p95Wait, double maxQueue, double served, double lost, double avgFee) {
    }

    @Test
    @DisplayName("점심 피크: 고정 배달팁 vs 동적 배달팁 (로봇 대기 시간·최대 대기열)")
    void compare() {
        DeliveryFeePolicy fixed = new DeliveryFeePolicy(0, 1.0, 1.0);      // Before: 항상 기본 배달팁
        DeliveryFeePolicy dynamic = new DeliveryFeePolicy(0.25, 0.8, 1.5); // After: 실제 설정값

        Result before = average(fixed);
        Result after = average(dynamic);

        System.out.println("=== 동적 배달팁 시뮬레이션 (로봇 5대, 점심 피크, 시드 30개 평균) ===");
        System.out.printf("%-6s | 평균 대기 %5.1f분 | p95 대기 %5.1f분 | 최대 대기열 %5.1f건 | 처리 %5.1f건 | 포기 %4.1f건 | 평균 배달팁 %,6.0f원%n",
                "고정", before.avgWait(), before.p95Wait(), before.maxQueue(), before.served(), before.lost(), before.avgFee());
        System.out.printf("%-6s | 평균 대기 %5.1f분 | p95 대기 %5.1f분 | 최대 대기열 %5.1f건 | 처리 %5.1f건 | 포기 %4.1f건 | 평균 배달팁 %,6.0f원%n",
                "동적", after.avgWait(), after.p95Wait(), after.maxQueue(), after.served(), after.lost(), after.avgFee());

        assertThat(after.avgWait()).isLessThan(before.avgWait());
        assertThat(after.maxQueue()).isLessThan(before.maxQueue());
    }

    private Result average(DeliveryFeePolicy policy) {
        double avgWait = 0, p95 = 0, maxQueue = 0, served = 0, lost = 0, fee = 0;
        for (int seed = 1; seed <= RUNS; seed++) {
            Result r = run(policy, new Random(seed));   // 고정·동적이 같은 시드 → 같은 손님 흐름
            avgWait += r.avgWait();
            p95 += r.p95Wait();
            maxQueue += r.maxQueue();
            served += r.served();
            lost += r.lost();
            fee += r.avgFee();
        }
        return new Result(avgWait / RUNS, p95 / RUNS, maxQueue / RUNS, served / RUNS, lost / RUNS, fee / RUNS);
    }

    private Result run(DeliveryFeePolicy policy, Random rnd) {
        Map<Integer, Integer> retries = new HashMap<>();   // 분 → 다시 오는 손님 수
        Deque<Integer> queue = new ArrayDeque<>();         // 로봇을 기다리는 주문 (주문한 분)
        int[] busyUntil = new int[ROBOTS];                  // 로봇이 다시 대기가 되는 분
        List<Integer> waits = new ArrayList<>();
        int maxQueue = 0;
        int lost = 0;
        int lastRetry = -1;
        long feeSum = 0;
        int ordered = 0;

        for (int t = 0; t < MAX_MINUTES; t++) {
            int idle = 0;
            for (int until : busyUntil) {
                if (until <= t) idle++;
            }

            // 1) 손님 도착 (새 손님 + 미뤘다가 다시 온 손님)
            int customers = (t < ARRIVAL_END ? poisson(rnd, arrivalRate(t)) : 0) + retries.getOrDefault(t, 0);
            for (int i = 0; i < customers; i++) {
                // 2) 지금 배달팁 (실제 계산식)
                DeliveryFeeQuote quote = policy.calculate(BASE_FEE, queue.size(), idle);
                // 3) 비싸지면 일부는 미룸 (할인일 때는 그대로 주문)
                double orderProb = Math.min(1.0, 1 - ELASTICITY * (quote.multiplier() - 1));
                if (rnd.nextDouble() < orderProb) {
                    queue.add(t);
                    feeSum += quote.fee();
                    ordered++;
                } else if (rnd.nextDouble() < RETRY_RATE) {
                    retries.merge(t + RETRY_AFTER, 1, Integer::sum);
                    lastRetry = Math.max(lastRetry, t + RETRY_AFTER);
                } else {
                    lost++;
                }
            }
            maxQueue = Math.max(maxQueue, queue.size());

            // 4) 대기 로봇에 오래된 주문부터 배정
            for (int r = 0; r < ROBOTS && !queue.isEmpty(); r++) {
                if (busyUntil[r] <= t) {
                    waits.add(t - queue.poll());
                    busyUntil[r] = t + 15 + rnd.nextInt(11);   // 배달 왕복 15~25분
                }
            }

            if (t >= ARRIVAL_END && queue.isEmpty() && t > lastRetry) {
                break;
            }
        }

        Collections.sort(waits);
        double avgWait = waits.stream().mapToInt(Integer::intValue).average().orElse(0);
        double p95 = waits.isEmpty() ? 0 : waits.get((int) Math.ceil(waits.size() * 0.95) - 1);
        double avgFee = ordered == 0 ? 0 : (double) feeSum / ordered;
        return new Result(avgWait, p95, maxQueue, waits.size(), lost, avgFee);
    }

    // 분당 평균 손님 수: 피크(30~90분)에 처리량(약 0.25건/분)의 2.4배
    private static double arrivalRate(int minute) {
        return (minute >= 30 && minute < 90) ? 0.6 : 0.15;
    }

    // 포아송 분포 난수 (Knuth)
    private static int poisson(Random rnd, double lambda) {
        double limit = Math.exp(-lambda);
        double p = 1.0;
        int k = 0;
        do {
            k++;
            p *= rnd.nextDouble();
        } while (p > limit);
        return k - 1;
    }
}