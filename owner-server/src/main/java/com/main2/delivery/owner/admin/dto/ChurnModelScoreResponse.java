package com.main2.delivery.owner.admin.dto;

import com.main2.delivery.owner.client.ChurnMlClient;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 이탈 예측 모델 하나의 테스트 성능 (DUDU-130). 관리자 화면 비교표 한 줄
// ml-python 응답(ChurnMlClient.ModelScore)은 snake_case 라 화면용으로 따로 둠
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChurnModelScoreResponse {
    private String name;              // logistic / random_forest / lightgbm
    private double trainAcc;          // 학습 정확도
    private double testAcc;           // 테스트 정확도 (학습과 10% 이상 차이 = 과적합)
    private double f1;
    private double auc;               // 모델 고르는 기준
    private double top10Precision;
    private double seconds;           // 학습 시간

    public static ChurnModelScoreResponse from(ChurnMlClient.ModelScore score) {
        return ChurnModelScoreResponse.builder()
                .name(score.name())
                .trainAcc(score.trainAcc())
                .testAcc(score.testAcc())
                .f1(score.f1())
                .auc(score.auc())
                .top10Precision(score.top10Precision())
                .seconds(score.seconds())
                .build();
    }
}
