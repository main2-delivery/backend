-- V11: 업주B DUDU-86 조리 예상 시간 저장, DUDU-98 가게 공지·임시 휴무

-- ① DUDU-86: 접수 때 점주가 고른 조리 예상 시간(분). 접수 전·기존 주문은 NULL
ALTER TABLE orders
    ADD COLUMN cooking_minutes INT NULL AFTER accepted_at,
    ADD CONSTRAINT ck_orders_cooking_minutes CHECK (cooking_minutes BETWEEN 5 AND 120);

-- ② DUDU-98: 가게 소개·가게 알림(공지). 안 쓰면 NULL
ALTER TABLE store
    ADD COLUMN description VARCHAR(500)  NULL AFTER image_url,     -- 가게 소개
    ADD COLUMN notice      VARCHAR(1000) NULL AFTER description;   -- 가게 알림. 고객 가게 상세에 표시

-- ③ DUDU-98: 임시 휴무 (휴무를 잡을 때만 한 줄. 지나간 휴무는 기록으로 남김)
--   휴무 중 = start_at <= 지금 < end_at 인 줄이 있음 (조회할 때 계산 → 끝나면 저절로 풀림)
CREATE TABLE store_closure (
    closure_id BIGINT       NOT NULL AUTO_INCREMENT,
    store_id   BIGINT       NOT NULL,
    start_at   DATETIME     NOT NULL,                     -- 휴무 시작
    end_at     DATETIME     NOT NULL,                     -- 휴무 끝
    reason     VARCHAR(200) NOT NULL,                     -- 고객에게 보여 줄 사유
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (closure_id),
    KEY idx_store_closure_store_end (store_id, end_at),   -- 지금·앞으로 휴무 조회 (end_at > 지금)
    CONSTRAINT ck_store_closure_period CHECK (end_at > start_at),
    CONSTRAINT fk_store_closure_store FOREIGN KEY (store_id) REFERENCES store (store_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
