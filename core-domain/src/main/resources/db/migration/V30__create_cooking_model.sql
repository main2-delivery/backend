-- V30: 조리 시간 모델 재학습 기록 (DUDU-116 노트북 07 자동 재학습)
-- 재학습 1번 = 1줄. ml-python 이 지금 모델 위에 새 완료 주문으로 보정층을 학습 → 같은 검증 구간에서 기존·후보 비교
-- 통과하면 ACTIVE(지금 쓰는 모델, source 별 1개), 이전 ACTIVE 는 RETIRED. 탈락하면 REJECTED (기존 유지)
-- 실제(배속 1)·시연(배속 > 1) 주문은 모델을 따로 학습 (시연 데이터가 실제 모델을 흔들지 않게)
-- 다음 재학습 표본 = 이 source 의 마지막 기록 trained_until 이후 조리 완료분

CREATE TABLE cooking_model (
    cooking_model_id BIGINT      NOT NULL AUTO_INCREMENT,
    version          VARCHAR(64) NOT NULL,   -- ml-python 이 만든 버전 (demo-20261223031500)
    source           VARCHAR(10) NOT NULL,   -- REAL(배속 1 주문) / DEMO(시연 배속 주문)
    base_version     VARCHAR(64) NOT NULL,   -- 학습을 시작한 기존 모델 (처음은 original)
    status           VARCHAR(10) NOT NULL,   -- ACTIVE / REJECTED / RETIRED
    train_count      INT         NOT NULL,   -- 학습 건수 (시간순 앞 70%)
    gate_count       INT         NOT NULL,   -- 교체 검증 건수 (뒤 30%)
    trained_until    DATETIME(3) NOT NULL,   -- 표본 중 마지막 조리 완료 시각
    old_mae          DOUBLE      NOT NULL,   -- 같은 검증 구간에서 기존 모델 P50 평균 절대 오차 (가상 분)
    new_mae          DOUBLE      NOT NULL,
    old_pinball      DOUBLE      NOT NULL,   -- P75 Pinball loss
    new_pinball      DOUBLE      NOT NULL,
    old_coverage     DOUBLE      NOT NULL,   -- P75 안에 끝난 비율 (목표 0.75)
    new_coverage     DOUBLE      NOT NULL,
    train_seconds    DOUBLE      NOT NULL,
    created_at       DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    activated_at     DATETIME(3) NULL,       -- ACTIVE 가 된 시각
    retired_at       DATETIME(3) NULL,       -- 다음 모델로 교체돼 내려간 시각
    PRIMARY KEY (cooking_model_id),
    UNIQUE KEY uk_cooking_model_version (version),
    KEY idx_cooking_model_source (source, created_at),
    CONSTRAINT ck_cooking_model_source CHECK (source IN ('REAL', 'DEMO')),
    CONSTRAINT ck_cooking_model_status CHECK (status IN ('ACTIVE', 'REJECTED', 'RETIRED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
