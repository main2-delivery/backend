-- V22: 도착 예측 비교 기록 (DUDU-41 3차)
-- 배달 1건 = 1줄. 같은 배달에 예측 3가지(P1 직선·P2 경로·P3 경로+신호)를 동시에 적용한 값과 실제 걸린 시간을 남김
-- 보정 후 예측 = 기준 예측 × 그 배달 전 보정값 → 분석 때 계산 (MAE 비교, 학습 곡선)
-- 시간은 모두 시연 배속 기준 초. 실제 시간 = 값 × time_scale
CREATE TABLE eta_observation (
    observation_id BIGINT   NOT NULL AUTO_INCREMENT,
    order_id       BIGINT   NOT NULL,
    store_id       BIGINT   NOT NULL,
    actual_seconds INT      NOT NULL,          -- 고객 집으로 출발 ~ 배달 완료
    crosswalks     INT      NOT NULL,          -- 출발할 때 경로 위 횡단보도 수
    p1_base        DOUBLE   NULL,              -- 출발할 때 예측 (보정 전)
    p2_base        DOUBLE   NULL,
    p3_base        DOUBLE   NULL,
    p1_factor      DOUBLE   NOT NULL,          -- 이 배달 전까지 학습된 가게 보정값
    p2_factor      DOUBLE   NOT NULL,
    p3_factor      DOUBLE   NOT NULL,
    time_scale     INT      NOT NULL,          -- 기록 당시 배속
    created_at     DATETIME NOT NULL,
    PRIMARY KEY (observation_id),
    UNIQUE KEY uk_eta_observation_order (order_id),            -- 완료 이벤트가 두 번 와도 한 줄
    KEY idx_eta_observation_store (store_id, observation_id)   -- 가게별 학습 곡선
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;