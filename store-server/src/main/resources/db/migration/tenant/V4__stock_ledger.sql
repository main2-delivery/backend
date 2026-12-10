-- V4: 재고 원장 (재고 수량이 바뀐 사건을 한 줄씩 쌓는 표)
--   원장은 추가만 한다. 고치거나 지우지 않는다 (append-only)
--   type        : INITIAL / ADJUST / INBOUND / DEDUCT / RESTORE  (Java enum LedgerType 이름)
--   delta       : 변화량 (+ 늘어남, - 줄어듦). 단위는 재료의 기준 단위 (g, ml, 개)
--   stock_after : 이 기록 직후 재고 수량
--   reason      : ADJUST 일 때만. 조정 사유 (Java enum AdjustReason 이름)
--   inbound_id  : INBOUND 일 때만. 어느 입고인지 (입고 표는 B3 에서 만듦)
--   order_id    : DEDUCT / RESTORE 일 때만. 어느 주문인지 (D 단계에서 사용)
CREATE TABLE stock_ledger (
    ledger_id     BIGINT      NOT NULL AUTO_INCREMENT,
    ingredient_id BIGINT      NOT NULL,
    type          VARCHAR(10) NOT NULL,
    delta         BIGINT      NOT NULL,
    stock_after   BIGINT      NOT NULL,
    reason        VARCHAR(20) NULL,
    inbound_id    BIGINT      NULL,
    order_id      BIGINT      NULL,
    created_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (ledger_id),
    KEY idx_stock_ledger_ingredient (ingredient_id, ledger_id),
    CONSTRAINT fk_stock_ledger_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id)
);

-- 이미 등록된 재료는 원장이 없으므로, 지금 수량을 첫 기록(INITIAL)으로 남긴다
-- → 모든 재료가 "원장 합계 = 현재 수량" 을 만족한 채로 시작
INSERT INTO stock_ledger (ingredient_id, type, delta, stock_after, created_at)
SELECT ingredient_id, 'INITIAL', stock, stock, created_at
FROM ingredient;