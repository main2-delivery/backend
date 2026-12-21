package com.main2.delivery.delivery.dispatch;

import java.util.List;

// 한 회차 배차 결과 = 짝 목록 + 실제로 쓴 배차 방식 (#39)
// 헝가리안이 실패해서 가까운 로봇 방식으로 대신한 경우도 시도 기록(dispatch_attempt)에 정확한 방식이 남게
public record DispatchPlan(List<DispatchPair> pairs, DispatchMethod method) {
}
