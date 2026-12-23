package com.main2.delivery.owner.admin.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 이탈 위험 고객 한 명 (DUDU-130). 연락처 등 개인정보는 넣지 않음 (고객 번호 + 닉네임)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChurnCustomerResponse {
    private Long userId;
    private String nickname;
    private double probability;          // 앞으로 30일 이탈 확률
    private String reasons;              // "최근 14일 활동 3회 · 마지막 주문 후 41일 · 결제 실패 2회"
    private int orders;                  // 최근 60일 주문 수
    private double daysSinceLastOrder;
}
