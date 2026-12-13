-- V7: 발주서 (B4)
--   purchase_order      : 거래처 1곳에 보내는 발주서 1장
--     status            : DRAFT(초안) → CONFIRMED(점주 확정) → PARTIALLY_RECEIVED(일부 입고) → RECEIVED(입고 완료)
--                         DRAFT·CONFIRMED 에서 CANCELLED(취소). 자동 발주(DUDU-42)도 DRAFT 까지만 만들고 확정은 점주
--     total_amount      : 품목 (포장 가격 × 포장 개수) 합 = 예상 금액. 실제 쓴 돈은 입고(inbound)에 남음
--   purchase_order_item : 발주 품목. 포장·가격은 발주 당시 ingredient_supplier 값을 복사 (나중에 가격이 바뀌어도 발주서는 그대로)
--     ordered_qty       : pack_qty × pack_count (기준 단위)
--     received_qty      : 지금까지 받은 양 (기준 단위). 주문보다 많이 받을 수도 있음 (실제 들어온 양이 재고)
--   inbound.purchase_order_id, inbound_item.purchase_order_item_id : 발주서로 받은 입고면 채움, 직접 입고는 NULL
CREATE TABLE purchase_order (
    purchase_order_id BIGINT       NOT NULL AUTO_INCREMENT,
    supplier_id       BIGINT       NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    expected_date     DATE         NULL,
    memo              VARCHAR(255) NULL,
    total_amount      BIGINT       NOT NULL,
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    confirmed_at      DATETIME     NULL,
    cancelled_at      DATETIME     NULL,
    PRIMARY KEY (purchase_order_id),
    KEY idx_purchase_order_status (status, purchase_order_id),
    KEY idx_purchase_order_supplier (supplier_id, purchase_order_id),
    CONSTRAINT fk_purchase_order_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (supplier_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE purchase_order_item (
    purchase_order_item_id BIGINT      NOT NULL AUTO_INCREMENT,
    purchase_order_id      BIGINT      NOT NULL,
    ingredient_id          BIGINT      NOT NULL,
    pack_name              VARCHAR(10) NOT NULL,
    pack_qty               BIGINT      NOT NULL,
    pack_price             BIGINT      NOT NULL,
    pack_count             BIGINT      NOT NULL,
    ordered_qty            BIGINT      NOT NULL,
    received_qty           BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (purchase_order_item_id),
    UNIQUE KEY uk_purchase_order_item (purchase_order_id, ingredient_id),
    CONSTRAINT fk_purchase_order_item_order FOREIGN KEY (purchase_order_id) REFERENCES purchase_order (purchase_order_id),
    CONSTRAINT fk_purchase_order_item_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

ALTER TABLE inbound
    ADD COLUMN purchase_order_id BIGINT NULL AFTER supplier_id,
    ADD CONSTRAINT fk_inbound_purchase_order FOREIGN KEY (purchase_order_id) REFERENCES purchase_order (purchase_order_id);

ALTER TABLE inbound_item
    ADD COLUMN purchase_order_item_id BIGINT NULL,
    ADD CONSTRAINT fk_inbound_item_purchase_order_item FOREIGN KEY (purchase_order_item_id) REFERENCES purchase_order_item (purchase_order_item_id);
