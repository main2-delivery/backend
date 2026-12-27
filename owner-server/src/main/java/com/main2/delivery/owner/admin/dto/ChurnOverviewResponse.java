package com.main2.delivery.owner.admin.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 관리자 이탈 위험 화면 (DUDU-130): 마지막 실행 성능 + 위험 단계별 인원 + 위험 높은 순 고객
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChurnOverviewResponse {
    private ChurnRunResponse run;             // 아직 한 번도 안 돌렸으면 null
    private long highRisk;                    // 확률 0.8 이상 0.9 미만 (위험)
    private long mediumRisk;                  // 0.6 이상 0.8 미만 (주의). 0.9 이상은 이미 떠난 고객으로 보고 뺌
    private List<ChurnCustomerResponse> customers;

    public static ChurnOverviewResponse empty() {
        return ChurnOverviewResponse.builder().customers(List.of()).build();
    }
}
