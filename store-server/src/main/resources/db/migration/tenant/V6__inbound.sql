-- V6: 입고 (B3)
--   inbound      : 입고 1건 = 송장 1장
--     supplier_id  : 거래처 (NULL 가능: 시장에서 급하게 산 것처럼 등록 안 된 곳)
--     total_amount : 품목 금액 합계 (원)
--     received_at  : 실제로 물건을 받은 시각 (기록한 시각 created_at 과 다를 수 있음)
--   inbound_item : 송장의 품목 한 줄
--     quantity     : 받은 양 (기준 단위 g·ml·개)
--     amount       : 이 품목에 쓴 돈 (원, 필수). 단위당 가격은 저장하지 않고 amount / quantity 로 계산
--   stock_ledger.inbound_id : V4 에서 미리 만든 칸에 FK 연결
CREATE TABLE inbound (
    inbound_id   BIGINT       NOT NULL AUTO_INCREMENT,
    supplier_id  BIGINT       NULL,
    total_amount BIGINT       NOT NULL,
    memo         VARCHAR(255) NULL,
    received_at  DATETIME     NOT NULL,
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (inbound_id),
    KEY idx_inbound_supplier (supplier_id, inbound_id),
    KEY idx_inbound_received_at (received_at),
    CONSTRAINT fk_inbound_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (supplier_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE inbound_item (
    inbound_item_id BIGINT NOT NULL AUTO_INCREMENT,
    inbound_id      BIGINT NOT NULL,
    ingredient_id   BIGINT NOT NULL,
    quantity        BIGINT NOT NULL,
    amount          BIGINT NOT NULL,
    PRIMARY KEY (inbound_item_id),
    CONSTRAINT fk_inbound_item_inbound FOREIGN KEY (inbound_id) REFERENCES inbound (inbound_id),
    CONSTRAINT fk_inbound_item_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

ALTER TABLE stock_ledger
    ADD CONSTRAINT fk_stock_ledger_inbound FOREIGN KEY (inbound_id) REFERENCES inbound (inbound_id);
