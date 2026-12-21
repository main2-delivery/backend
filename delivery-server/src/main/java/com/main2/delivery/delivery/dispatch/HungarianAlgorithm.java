package com.main2.delivery.delivery.dispatch;

import java.util.Arrays;

// 헝가리안 알고리즘 (#39, 라이브러리 없이 직접 구현). 스프링과 무관한 순수 계산이라 숫자만 넣고 테스트 가능
// 입력: cost[행][열] = 행(배달) i에 열(로봇) j를 붙이는 비용. 행 수 <= 열 수
// 출력: result[i] = 배달 i에 붙은 로봇 번호. 모든 행이 서로 다른 열 하나씩 받고, 비용 합이 최소
//
// 원리 (포텐셜 방식, O(n²m))
//  - 행마다 u, 열마다 v라는 "할인값"을 두고, cost - u - v 가 0인 칸(빈틈없는 칸)만 짝으로 쓸 수 있게 한다
//  - 행을 하나씩 추가하면서, 빈틈없는 칸만 따라가 비어 있는 열을 찾는다 (증가 경로)
//  - 못 찾으면 할인값을 가장 작은 틈만큼 조정해서 새 빈틈없는 칸을 만든다 (delta)
//  - 찾으면 그 경로를 따라 짝을 한 칸씩 밀어 바꾼다 → 기존 짝은 유지되면서 행이 하나 늘어남
public final class HungarianAlgorithm {

    private HungarianAlgorithm() {
    }

    public static int[] solve(double[][] cost) {
        int n = cost.length;        // 행(배달) 수
        int m = cost[0].length;     // 열(로봇) 수
        if (n > m) {
            throw new IllegalArgumentException("행 수(" + n + ")가 열 수(" + m + ")보다 많을 수 없음");
        }

        // 계산 편하게 1번부터 씀. 0번 열은 "아직 짝 없음"을 뜻하는 가짜 열
        double[] u = new double[n + 1];   // 행 할인값
        double[] v = new double[m + 1];   // 열 할인값
        int[] p = new int[m + 1];         // p[j] = 열 j에 짝 지어진 행 (0이면 비어 있음)
        int[] way = new int[m + 1];       // way[j] = 열 j에 오기 직전 열 (경로 되짚기용)

        for (int i = 1; i <= n; i++) {
            p[0] = i;                     // 새 행 i를 가짜 열 0에 임시로 둠
            int j0 = 0;
            double[] minv = new double[m + 1];   // 열마다 지금까지 본 가장 작은 틈
            Arrays.fill(minv, Double.MAX_VALUE);
            boolean[] used = new boolean[m + 1]; // 이번 탐색에서 이미 지나간 열

            // 빈 열에 닿을 때까지 경로를 넓힘
            do {
                used[j0] = true;
                int i0 = p[j0];
                double delta = Double.MAX_VALUE;
                int j1 = 0;
                for (int j = 1; j <= m; j++) {
                    if (used[j]) {
                        continue;
                    }
                    double gap = cost[i0 - 1][j - 1] - u[i0] - v[j];
                    if (gap < minv[j]) {
                        minv[j] = gap;
                        way[j] = j0;
                    }
                    if (minv[j] < delta) {
                        delta = minv[j];
                        j1 = j;
                    }
                }
                // 할인값 조정: 지나온 쪽은 틈을 유지, 나머지는 delta만큼 틈이 줄어듦 → j1이 빈틈없는 칸이 됨
                for (int j = 0; j <= m; j++) {
                    if (used[j]) {
                        u[p[j]] += delta;
                        v[j] -= delta;
                    } else {
                        minv[j] -= delta;
                    }
                }
                j0 = j1;
            } while (p[j0] != 0);

            // 찾은 경로를 거꾸로 되짚으며 짝을 한 칸씩 밀어 바꿈
            do {
                int j1 = way[j0];
                p[j0] = p[j1];
                j0 = j1;
            } while (j0 != 0);
        }

        // 열 기준 결과를 행 기준으로 뒤집기 (0번부터)
        int[] result = new int[n];
        Arrays.fill(result, -1);
        for (int j = 1; j <= m; j++) {
            if (p[j] != 0) {
                result[p[j] - 1] = j - 1;
            }
        }
        return result;
    }
}
