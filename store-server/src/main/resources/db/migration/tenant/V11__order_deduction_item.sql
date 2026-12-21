-- V11: 접수한 주문의 메뉴별 수량 (실사 보정 DUDU-65)
--   order_deduction_item : 주문 1건의 메뉴 1종 = 1줄 (같은 메뉴가 두 줄로 와도 합쳐서 1줄)
--     원장(stock_ledger) DEDUCT 는 "주문에서 재료가 몇 g 빠졌나"만 남기고 어느 메뉴 몫인지는 모름
--     → 실사 구간마다 메뉴별 판매 수를 알아야 과거 구간을 지금 레시피로 다시 계산하고 메뉴별 보정을 추정할 수 있음
--     레시피가 없어 뺄 재료가 없던 주문도 남김 (판매 수 자체가 학습 데이터)
--     menu_id 에 FK 를 걸지 않음: 메뉴 복사본(menu)이 아직 없거나 늦게 와도 차감·기록이 실패하지 않게
CREATE TABLE order_deduction_item (
    order_id   BIGINT NOT NULL,
    menu_id    BIGINT NOT NULL,
    quantity   BIGINT NOT NULL,
    PRIMARY KEY (order_id, menu_id),
    KEY idx_order_deduction_item_menu (menu_id),
    CONSTRAINT fk_order_deduction_item_order FOREIGN KEY (order_id) REFERENCES order_deduction (order_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
