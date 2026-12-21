-- V16: 타임딜 선착순 반값 (DUDU-113)
-- time_deal : 타임딜 (한 번에 하나만 열림, 브랜드 하나 + 메뉴 하나)
-- orders    : 타임딜 번호와 할인액을 주문 시점 값으로 복사 (total_price = 메뉴 + 배달팁 - 쿠폰 할인 - 타임딜 할인)
CREATE TABLE time_deal (
    deal_id          BIGINT       NOT NULL AUTO_INCREMENT,
    brand_keyword    VARCHAR(50)  NOT NULL,             -- 가게 이름에 들어가는 브랜드 (예: BBQ)
    menu_keyword     VARCHAR(100) NOT NULL,             -- 대상 메뉴 이름 (예: 황금올리브)
    discount_percent INT          NOT NULL,             -- 할인율 (50 = 반값)
    total_quantity   INT          NOT NULL,             -- 전체 수량
    starts_at        DATETIME     NOT NULL,
    ends_at          DATETIME     NOT NULL,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (deal_id),
    KEY idx_time_deal_period (starts_at, ends_at),
    CONSTRAINT ck_time_deal CHECK (total_quantity > 0 AND discount_percent BETWEEN 1 AND 100)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

ALTER TABLE orders
    ADD COLUMN time_deal_id       BIGINT NULL              AFTER discount_amount,
    ADD COLUMN time_deal_discount INT    NOT NULL DEFAULT 0 AFTER time_deal_id,
    ADD KEY idx_orders_time_deal (time_deal_id);