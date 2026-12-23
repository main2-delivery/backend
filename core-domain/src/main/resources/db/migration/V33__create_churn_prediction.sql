-- V33: 고객 이탈 예측 결과 (DUDU-130)
-- owner-server 가 행동 로그(user_activity_log)로 특성 CSV 를 저장소(S3 / 개발 폴더)에 올리고
-- ml-python 이 그 CSV 로 모델 3개(로지스틱·랜덤포레스트·LightGBM)를 비교·예측 → 결과만 여기에 저장
-- 매일 07시 + 관리자 "지금 다시 예측". 최근 30번만 남기고 지움 (예측은 다시 돌리면 되는 값이라)

-- 실행 한 번 = 학습·평가·예측 한 번
CREATE TABLE churn_run (
    run_id          BIGINT        NOT NULL AUTO_INCREMENT,
    model_version   VARCHAR(40)   NOT NULL,                 -- ml-python 이 붙인 학습 시각 버전 (churn-20261223-220000)
    run_key         VARCHAR(20)   NOT NULL,                 -- 저장소 폴더 이름 (churn/<run_key>/ 에 CSV·model.pkl·metrics.json)
    best_model      VARCHAR(20)   NOT NULL,                 -- 뽑힌 모델 logistic / random_forest / lightgbm
    model_scores    VARCHAR(2000) NOT NULL,                 -- 모델 3개 비교표 JSON [{"name":"lightgbm","auc":0.81,...}]
    auc             DECIMAL(5,4)  NOT NULL,                 -- 뽑힌 모델의 테스트 20% AUC (0.5 = 찍기, 1 = 완벽)
    top10_precision DECIMAL(5,4)  NOT NULL,                 -- 위험 상위 10% 중 실제 이탈 비율
    base_rate       DECIMAL(5,4)  NOT NULL,                 -- 전체 이탈 비율 (top10_precision 과 비교)
    train_rows      INT           NOT NULL,
    test_rows       INT           NOT NULL,
    predict_rows    INT           NOT NULL,
    importance      VARCHAR(2000) NOT NULL,                 -- 특징별 중요도 JSON {"activity_recent14": 0.31, ...}
    trigger_type    VARCHAR(20)   NOT NULL,                 -- SCHEDULED / MANUAL
    ran_at          DATETIME      NOT NULL,
    PRIMARY KEY (run_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- 고객별 예측. 개인정보는 없음 (user_id 만, 화면 표시 이름은 user 테이블에서 조인)
CREATE TABLE churn_prediction (
    run_id                BIGINT        NOT NULL,
    user_id               BIGINT        NOT NULL,
    probability           DECIMAL(5,4)  NOT NULL,           -- 앞으로 30일 이탈 확률
    reasons               VARCHAR(200)  NULL,               -- 확률을 가장 많이 올린 특징 이름 (쉼표로)
    orders                INT           NOT NULL,           -- 최근 60일 주문 수 (화면 참고용)
    days_since_last_order DECIMAL(6,1)  NOT NULL,           -- 마지막 주문 후 지난 날
    PRIMARY KEY (run_id, user_id),
    KEY idx_churn_prediction_rank (run_id, probability),   -- 한 실행 안에서 확률 높은 순
    CONSTRAINT fk_churn_prediction_run FOREIGN KEY (run_id) REFERENCES churn_run (run_id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
