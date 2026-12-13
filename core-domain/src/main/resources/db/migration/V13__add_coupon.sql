-- V13: 선착순 쿠폰 (DUDU-41)
-- coupon_event : 쿠폰 이벤트 (관리자가 등록). issued_count 는 DB 기준 발급 수 → Redis 재고를 다시 맞출 때 기준
-- user_coupon  : 고객이 받은 쿠폰. (event_id, user_id) UNIQUE 가 1인 1장의 마지막 방어선
-- orders       : 쓴 쿠폰과 할인액을 주문 시점 값으로 복사 (total_price = 메뉴 + 배달팁 - 할인)
CREATE TABLE coupon_event (
    event_id         BIGINT      NOT NULL AUTO_INCREMENT,
    name             VARCHAR(50) NOT NULL,
    discount_amount  INT         NOT NULL,              -- 정액 할인 (원)
    min_order_amount INT         NOT NULL DEFAULT 0,    -- 쓸 수 있는 최소 메뉴 금액
    total_quantity   INT         NOT NULL,              -- 발급 한도
    issued_count     INT         NOT NULL DEFAULT 0,    -- DB 기준 발급 수
    valid_days       INT         NOT NULL DEFAULT 7,    -- 발급 후 사용 가능 일수
    starts_at        DATETIME    NOT NULL,              -- 발급 시작
    ends_at          DATETIME    NOT NULL,              -- 발급 끝
    created_at       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (event_id),
    KEY idx_coupon_event_period (starts_at, ends_at),
    CONSTRAINT ck_coupon_event_count CHECK (total_quantity > 0 AND discount_amount > 0 AND issued_count <= total_quantity)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE user_coupon (
    coupon_id     BIGINT      NOT NULL AUTO_INCREMENT,
    event_id      BIGINT      NOT NULL,
    user_id       BIGINT      NOT NULL,
    status        VARCHAR(20) NOT NULL DEFAULT 'ISSUED',   -- ISSUED(사용 전) / USED(사용함). 만료는 expires_at 으로 판단
    expires_at    DATETIME    NOT NULL,
    used_order_id BIGINT      NULL,                        -- 이 쿠폰을 쓴 주문 (취소되면 NULL 로 복구)
    used_at       DATETIME    NULL,
    created_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,   -- 발급 시각
    updated_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (coupon_id),
    UNIQUE KEY uk_user_coupon_event_user (event_id, user_id),   -- 1인 1장
    KEY idx_user_coupon_user (user_id, status, expires_at),     -- 내 쿠폰함
    KEY idx_user_coupon_order (used_order_id),                  -- 주문 취소 시 복구
    CONSTRAINT fk_user_coupon_event FOREIGN KEY (event_id) REFERENCES coupon_event (event_id),
    CONSTRAINT fk_user_coupon_user  FOREIGN KEY (user_id)  REFERENCES `user` (user_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

ALTER TABLE orders
    ADD COLUMN coupon_id       BIGINT NULL            AFTER delivery_fee,
    ADD COLUMN discount_amount INT    NOT NULL DEFAULT 0 AFTER coupon_id;