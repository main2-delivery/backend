package com.main2.delivery.owner.admin.dto;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 이탈 예측 실행 한 번의 성능·요약 (DUDU-130)
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChurnRunResponse {
    private Long runId;
    private String modelVersion;
    private String runKey;                    // 저장소 폴더 (churn/<runKey>/ 에 CSV·model.pkl·metrics.json)
    private String bestModel;                 // logistic / random_forest / lightgbm
    private List<ChurnModelScoreResponse> models;    // 모델 3개 비교표 (테스트 20% 기준)
    private double auc;                       // 뽑힌 모델의 테스트 AUC. 0.5 = 찍기, 1 = 완벽
    private double top10Precision;            // 위험 상위 10% 중 실제 이탈 비율
    private double baseRate;                  // 전체 이탈 비율 (top10Precision 과 비교)
    private int trainRows;
    private int testRows;
    private int predictRows;
    private Map<String, Double> importance;   // 한국어 특징 이름 → 중요도 (큰 순)
    private String triggerType;               // SCHEDULED / MANUAL
    private LocalDateTime ranAt;
}
