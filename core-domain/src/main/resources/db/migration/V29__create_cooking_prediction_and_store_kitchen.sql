-- V29: 주방 모드(기본·자동 접수·바쁨) + 조리 시간 예측 기록 (DUDU-117, DUDU-68 바쁨 모드)
-- 1) store_kitchen      : 가게별 주방 모드 (줄이 없으면 MANUAL)
-- 2) cooking_prediction : 주문 1건 = 1줄. ml-python 예측값 + 접수 정보(접수 순간 배속)
--    학습 정답(가상 분) = (orders.cooked_at - orders.accepted_at) × sim_speed → 실제 조리 분은 따로 저장하지 않음
-- 모델 이력·재학습 표본 테이블은 재학습을 만들 때 V30 이후로 추가
-- orders FK 없음: eta_observation 과 같은 기록용 표, 시연 시드 정리(DELETE FROM orders)를 막지 않게

CREATE TABLE store_kitchen (
    store_id        BIGINT      NOT NULL,
    kitchen_mode    VARCHAR(10) NOT NULL DEFAULT 'MANUAL',   -- MANUAL(점주가 직접) / AUTO(P50 자동 접수) / BUSY(P75 자동 접수 + 폭주 자동 거절)
    mode_changed_at DATETIME(3) NULL,                        -- 마지막으로 바꾼 시각
    PRIMARY KEY (store_id),
    CONSTRAINT ck_store_kitchen_mode CHECK (kitchen_mode IN ('MANUAL', 'AUTO', 'BUSY'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE cooking_prediction (
    order_id         BIGINT       NOT NULL,
    store_id         BIGINT       NOT NULL,
    request_mode     VARCHAR(10)  NOT NULL,   -- 예측 때 주방 모드: NORMAL(추천만) / AUTO(자동 접수 판단) / BUSY(자동 접수·거절 판단)
    source           VARCHAR(10)  NOT NULL,   -- MODEL(ml-python) / STATS(통계 대체) / NONE(예측 없음)
    model_version    VARCHAR(64)  NULL,       -- MODEL 일 때 ml-python 이 준 버전
    p50_minutes      DOUBLE       NULL,       -- 보정 후 P50 (가상 분)
    p75_minutes      DOUBLE       NULL,       -- 보정 후 P75 (가상 분)
    display_minutes  INT          NULL,       -- 화면 추천값 (5분 단위)
    decision         VARCHAR(20)  NULL,       -- MANUAL / AUTO_ELIGIBLE(자동 접수) / REVIEW(자동 모드 60분 초과, 점주) / RESTRICTED(바쁨 모드 폭주, 자동 거절)
    features         JSON         NULL,       -- 예측 때 넣은 입력 13개 그대로 (재학습 재료)
    accepted_kind    VARCHAR(10)  NULL,       -- 접수되면 MANUAL(점주) / AUTO(자동 접수·바쁨 모드)
    promised_minutes INT          NULL,       -- 실제로 약속한 조리 분 (= orders.cooking_minutes)
    sim_speed        DOUBLE       NULL,       -- 접수 순간 배속 (DUDU-58). 조리 중 배속 변경은 409 로 막혀 있음
    predicted_at     DATETIME(3)  NULL,
    auto_held_at     DATETIME(3)  NULL,       -- 점주가 팝업을 건드려 자동 접수·거절 예약을 멈춘 시각 (직접 처리)
    accepted_at      DATETIME(3)  NULL,       -- 20배속이면 실제 1초 = 가상 20초 → 밀리초까지
    created_at       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (order_id),
    KEY idx_cooking_prediction_store (store_id, accepted_at),   -- 가게별 최근 접수 기록
    CONSTRAINT ck_cooking_prediction_mode   CHECK (request_mode IN ('NORMAL', 'AUTO', 'BUSY')),
    CONSTRAINT ck_cooking_prediction_source CHECK (source IN ('MODEL', 'STATS', 'NONE')),
    CONSTRAINT ck_cooking_prediction_kind   CHECK (accepted_kind IS NULL OR accepted_kind IN ('MANUAL', 'AUTO')),
    CONSTRAINT ck_cooking_prediction_speed  CHECK (sim_speed IS NULL OR sim_speed BETWEEN 1 AND 60)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
