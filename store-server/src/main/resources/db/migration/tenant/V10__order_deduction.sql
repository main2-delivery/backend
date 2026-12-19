-- V10: 주문 재고 차감 처리 기록 (D)
--   order_deduction : 접수(ORDER_ACCEPTED)된 주문 1건 = 1줄. "이 주문은 이미 재고를 뺐다"는 표시
--     order_id      : PK → 같은 주문 이벤트가 두 번 와도(재시도·중복 전달) 두 번째 INSERT 는 0줄 → 한 번만 차감
--                     레시피가 없어 뺄 재료가 없던 주문도 남김 (다시 와도 계산하지 않게)
--     accepted_at   : 점주가 접수한 시각 (이벤트 occurredAt, UTC). 원장 created_at 은 처리한 시각이라 따로 남김
--   차감 자체(재료별 얼마)는 stock_ledger 의 DEDUCT 줄 (order_id 로 연결)
CREATE TABLE order_deduction (
    order_id    BIGINT      NOT NULL,
    accepted_at DATETIME(6) NULL,
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- 주문별 차감 내역을 빨리 찾기 (나중에 접수 후 취소 → 복원할 때)
CREATE INDEX idx_stock_ledger_order ON stock_ledger (order_id);
