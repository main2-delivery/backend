-- V34: 매장별 조리 시간 모델 학습 기록 (DUDU-116 매장별 학습)
-- 한 매장에서 점주가 직접 접수(accepted_kind = MANUAL)하고 조리 완료한 주문이 30건 쌓일 때마다 1줄
-- ml-python 이 지금 모델(공통 모델 또는 이 매장의 이전 모델) 위에 매장 보정층을 학습 → 같은 검증 주문으로 기존·후보 비교
-- 통과하면 ACTIVE(매장·source 별 1개), 이전 ACTIVE 는 RETIRED. 탈락하면 REJECTED (기존 모델 유지, 점주 화면도 그대로)
-- 실제(배속 1)·시연(배속 > 1) 주문은 따로 학습. 다음 학습 표본 = 이 매장·source 마지막 기록 trained_until 이후 완료분 (중복 학습 X)
-- 공통 모델 기록(cooking_model, V30)과는 따로 둔다: 공통 모델 재학습·관리자 합성 재학습이 매장 모델을 바꾸지 않게

CREATE TABLE cooking_store_model (
    cooking_store_model_id BIGINT      NOT NULL AUTO_INCREMENT,
    store_id         BIGINT      NOT NULL,
    version          VARCHAR(64) NOT NULL,   -- ml-python 이 만든 버전 (store-demo-3-20261226153000123456)
    source           VARCHAR(10) NOT NULL,   -- REAL(배속 1 주문) / DEMO(시연 배속 주문)
    base_version     VARCHAR(64) NOT NULL,   -- 학습을 시작한 모델 (공통 모델 버전 또는 이 매장의 이전 모델)
    status           VARCHAR(10) NOT NULL,   -- ACTIVE / REJECTED / RETIRED
    train_count      INT         NOT NULL,   -- 학습 건수 (시간순 앞 70%)
    gate_count       INT         NOT NULL,   -- 검증 건수 (뒤 30%)
    trained_until    DATETIME(3) NOT NULL,   -- 표본 중 마지막 조리 완료 시각
    old_mae          DOUBLE      NOT NULL,   -- 같은 검증 주문에서 기존 모델 P50 평균 절대 오차 (가상 분)
    new_mae          DOUBLE      NOT NULL,
    old_pinball      DOUBLE      NOT NULL,   -- P75 Pinball loss
    new_pinball      DOUBLE      NOT NULL,
    old_coverage     DOUBLE      NOT NULL,   -- P75 안에 끝난 비율 (목표 0.75)
    new_coverage     DOUBLE      NOT NULL,
    train_seconds    DOUBLE      NOT NULL,
    created_at       DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    activated_at     DATETIME(3) NULL,
    retired_at       DATETIME(3) NULL,
    PRIMARY KEY (cooking_store_model_id),
    UNIQUE KEY uk_cooking_store_model_version (version),
    KEY idx_cooking_store_model_store (store_id, source, created_at),
    CONSTRAINT ck_cooking_store_model_source CHECK (source IN ('REAL', 'DEMO')),
    CONSTRAINT ck_cooking_store_model_status CHECK (status IN ('ACTIVE', 'REJECTED', 'RETIRED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
