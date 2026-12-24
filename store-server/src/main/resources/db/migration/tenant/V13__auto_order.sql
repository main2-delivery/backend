-- V13: 자동 발주 (DUDU-42)
--   auto_order_setting   : 가게 자동 발주 켜기/끄기 (한 줄). 처음엔 꺼짐 → 점주가 점검 화면을 보고 켬
--                          자동 발주 계산은 이 줄을 잠가(FOR UPDATE) 한 번에 하나씩만 → 같은 거래처 초안이 두 장 생기지 않음
--   ingredient.auto_order: 재료별 자동 발주. NULL = 기본(레시피에 쓰이는 재료면 켜짐, 아니면 꺼짐), 1 = 켬, 0 = 끔
--   supplier.lead_time_days : 배송기간(일). 점주가 넣음, 비어 있어도 됨. 초안의 입고 예정일 = 오늘 + 배송기간
--   auto_order_plan      : 자동 발주 계산 한 번 (거래처 1곳). 만든·고친 발주서 초안과 연결
--   auto_order_plan_item : 그때 재료별 예측과 발주량. 나중에 실제 사용량과 비교해 예측이 맞았는지 본다 (학습에는 쓰지 않음)
--     method : model = LightGBM, recent = 쓴 만큼 시키기 (가게·재료 기록 8주 미만)
--     daily  : 오늘부터 N일 하루 예측 (쉼표로 이은 숫자)
CREATE TABLE auto_order_setting (
    setting_id TINYINT    NOT NULL DEFAULT 1,
    enabled    TINYINT(1) NOT NULL DEFAULT 0,
    updated_at DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (setting_id),
    CONSTRAINT ck_auto_order_setting_single CHECK (setting_id = 1)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

INSERT INTO auto_order_setting (setting_id, enabled) VALUES (1, 0);

ALTER TABLE ingredient
    ADD COLUMN auto_order TINYINT(1) NULL AFTER safety_stock;

ALTER TABLE supplier
    ADD COLUMN lead_time_days INT NULL AFTER memo;

CREATE TABLE auto_order_plan (
    plan_id               BIGINT      NOT NULL AUTO_INCREMENT,
    purchase_order_id     BIGINT      NULL,
    supplier_id           BIGINT      NOT NULL,
    trigger_ingredient_id BIGINT      NOT NULL,
    model_action          VARCHAR(10) NOT NULL,
    created_at            DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (plan_id),
    KEY idx_auto_order_plan_order (purchase_order_id, plan_id),
    KEY idx_auto_order_plan_supplier (supplier_id, plan_id),
    CONSTRAINT fk_auto_order_plan_order FOREIGN KEY (purchase_order_id) REFERENCES purchase_order (purchase_order_id),
    CONSTRAINT fk_auto_order_plan_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (supplier_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE auto_order_plan_item (
    plan_id        BIGINT        NOT NULL,
    ingredient_id  BIGINT        NOT NULL,
    method         VARCHAR(10)   NOT NULL,
    history_days   INT           NOT NULL,
    horizon_days   INT           NOT NULL,
    forecast_total BIGINT        NOT NULL,
    daily          VARCHAR(1000) NOT NULL,
    stock          BIGINT        NOT NULL,
    incoming       BIGINT        NOT NULL,
    safety_stock   BIGINT        NOT NULL,
    order_qty      BIGINT        NOT NULL,
    pack_count     BIGINT        NOT NULL,
    PRIMARY KEY (plan_id, ingredient_id),
    CONSTRAINT fk_auto_order_plan_item_plan FOREIGN KEY (plan_id) REFERENCES auto_order_plan (plan_id),
    CONSTRAINT fk_auto_order_plan_item_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
