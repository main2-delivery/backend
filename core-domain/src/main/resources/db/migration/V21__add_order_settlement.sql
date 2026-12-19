-- V21: 주문 정산 내역 (DUDU-114)
-- 배달 완료된 주문마다 한 줄. 그때 적용한 요율과 금액을 그대로 남겨, 요율이 바뀌어도 지난 금액이 바뀌지 않게 함
-- 금액 기준: 메뉴 금액(menu_amount), 배달팁은 고객 부담이라 제외 (12-11 확정)
CREATE TABLE order_settlement (
    settlement_id    BIGINT        NOT NULL AUTO_INCREMENT,
    order_id         BIGINT        NOT NULL,
    store_id         BIGINT        NOT NULL,
    menu_amount      INT           NOT NULL,              -- 매출 기준 금액
    owner_discount   INT           NOT NULL DEFAULT 0,    -- 점주 부담 할인 (쿠폰 정책 전까지 0)
    commission_rate  DECIMAL(5, 4) NOT NULL,              -- 중개 수수료율 (0.0680)
    payment_fee_rate DECIMAL(5, 4) NOT NULL,              -- 결제 수수료율 (0.0300)
    vat_rate         DECIMAL(5, 4) NOT NULL,              -- 수수료 부가세율 (0.1000)
    commission_fee   INT           NOT NULL,              -- 중개 수수료
    payment_fee      INT           NOT NULL,              -- 결제 수수료
    vat              INT           NOT NULL,              -- 수수료 부가세
    payout_amount    INT           NOT NULL,              -- 입금 예정액
    delivered_at     DATETIME      NOT NULL,              -- 정산 기준 시각 (배달 완료)
    created_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (settlement_id),
    UNIQUE KEY uk_settlement_order (order_id),            -- 주문당 한 줄 (이벤트가 두 번 와도 중복 저장 안 됨)
    KEY idx_settlement_store_delivered (store_id, delivered_at), -- 가게별 기간 조회 (영수증·리포트)
    CONSTRAINT fk_settlement_order FOREIGN KEY (order_id) REFERENCES orders (order_id),
    CONSTRAINT fk_settlement_store FOREIGN KEY (store_id) REFERENCES store (store_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
