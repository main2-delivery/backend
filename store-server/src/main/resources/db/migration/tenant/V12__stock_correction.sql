-- V12: 실사 보정 (DUDU-65)
--   stocktake_interval : 실사 구간 요약. 같은 재료를 센 날 ~ 다음 센 날 = 1줄
--     실사(ADJUST·STOCKTAKE)를 저장할 때 직전 실사(또는 처음 등록 INITIAL)부터 이번 실사까지를 한 번만 집계해서 남김
--     → 보정 계산 때 원장(가게당 연 수십만 줄)을 매번 훑지 않고 이 표(재료당 연 수십 줄)만 읽음. 원장은 그대로 원본
--     actual_usage = start_stock + inbound − explained − end_stock (실제로 쓴 양)
--     explained    : 사유가 있는 조정(폐기·분실·기타)으로 줄어든 양. 원인을 아는 감소라 로스 계산에서 뺌
--   stocktake_interval_sold : 구간 안에 팔린 메뉴별 개수 (모든 메뉴. 나중에 레시피에 메뉴가 추가돼도 다시 계산 가능)
--   correction_suggestion   : 보정 계산 결과 (메뉴×재료 1줄). 계산할 때마다 쌓임 = 가게별 모델 계수 기록
--     k           : 지금 레시피 대비 실제 사용 배수, sd: 그 추정의 흔들림, k_common: 재료 공통값, waste_per_day: 하루 로스
--     suggest     : 제안 여부. status 는 제안일 때만 PENDING → APPLIED(반영) / DISMISSED(나중에) / SUPERSEDED(새 계산으로 대체)
--                   제안이 아닌 줄은 NONE (기록용)
CREATE TABLE stocktake_interval (
    interval_id     BIGINT   NOT NULL AUTO_INCREMENT,
    ingredient_id   BIGINT   NOT NULL,
    start_ledger_id BIGINT   NOT NULL,
    end_ledger_id   BIGINT   NOT NULL,
    start_at        DATETIME NOT NULL,
    end_at          DATETIME NOT NULL,
    start_stock     BIGINT   NOT NULL,
    end_stock       BIGINT   NOT NULL,
    inbound         BIGINT   NOT NULL,
    explained       BIGINT   NOT NULL,
    actual_usage    BIGINT   NOT NULL,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (interval_id),
    UNIQUE KEY uk_stocktake_interval_end (end_ledger_id),
    KEY idx_stocktake_interval_ingredient (ingredient_id, interval_id),
    CONSTRAINT fk_stocktake_interval_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE stocktake_interval_sold (
    interval_id BIGINT NOT NULL,
    menu_id     BIGINT NOT NULL,
    quantity    BIGINT NOT NULL,
    PRIMARY KEY (interval_id, menu_id),
    CONSTRAINT fk_stocktake_interval_sold_interval FOREIGN KEY (interval_id) REFERENCES stocktake_interval (interval_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE correction_suggestion (
    suggestion_id  BIGINT        NOT NULL AUTO_INCREMENT,
    ingredient_id  BIGINT        NOT NULL,
    menu_id        BIGINT        NOT NULL,
    computed_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    interval_count INT           NOT NULL,
    recipe_qty     BIGINT        NOT NULL,
    k              DECIMAL(8, 5) NOT NULL,
    sd             DECIMAL(8, 5) NOT NULL,
    k_common       DECIMAL(8, 5) NOT NULL,
    waste_per_day  DECIMAL(14, 2) NOT NULL,
    new_qty        BIGINT        NOT NULL,
    suggest        TINYINT(1)    NOT NULL,
    status         VARCHAR(12)   NOT NULL,
    responded_at   DATETIME      NULL,
    PRIMARY KEY (suggestion_id),
    KEY idx_correction_suggestion_ingredient (ingredient_id, suggestion_id),
    KEY idx_correction_suggestion_status (status, suggestion_id),
    CONSTRAINT fk_correction_suggestion_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- 구간 안 판매 수를 주문 처리 시각으로 찾음
CREATE INDEX idx_order_deduction_created ON order_deduction (created_at);
