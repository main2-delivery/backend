-- V7: PG 결제(토스페이먼츠) 연동 (DUDU-71)
-- payment        : 주문 1건 = 결제 1건. 승인 검증(금액·상태·멱등)에 필요한 컬럼 추가
-- payment_cancel : 환불 1번 = 1행 (전액·부분 환불이 여러 번 생길 수 있어서 분리)

ALTER TABLE payment
    ADD COLUMN pg_order_id     VARCHAR(64)  NOT NULL                 AFTER order_id,       -- 토스에 보내는 주문번호 (서버 생성)
    ADD COLUMN payment_key     VARCHAR(200) NULL                     AFTER pg_order_id,    -- 토스 결제 키 (인증 후 받음)
    ADD COLUMN amount          INT          NOT NULL                 AFTER payment_key,    -- 결제해야 할 금액 (승인 검증 기준)
    ADD COLUMN balance_amount  INT          NOT NULL                 AFTER amount,         -- 남은 결제 금액 (환불 가능 금액)
    ADD COLUMN status          VARCHAR(20)  NOT NULL DEFAULT 'READY' AFTER balance_amount, -- READY / IN_PROGRESS / DONE / PARTIAL_CANCELED / CANCELED / FAILED
    ADD COLUMN method          VARCHAR(20)  NULL                     AFTER status,         -- 결제수단 (토스 응답)
    ADD COLUMN idempotency_key VARCHAR(64)  NOT NULL                 AFTER method,         -- 승인 API 멱등키 (재시도 시 같은 값)
    ADD COLUMN fail_code       VARCHAR(50)  NULL                     AFTER idempotency_key,
    ADD COLUMN fail_message    VARCHAR(255) NULL                     AFTER fail_code,
    ADD COLUMN pg_response     TEXT         NULL                     AFTER fail_message,   -- 마지막 토스 응답 원문 (분쟁·대사·디버깅)
    ADD COLUMN approved_at     DATETIME     NULL                     AFTER pg_response,
    ADD COLUMN created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    ADD UNIQUE KEY uk_payment_pg_order_id (pg_order_id),
    ADD UNIQUE KEY uk_payment_payment_key (payment_key),
    ADD KEY idx_payment_status (status, created_at);                                      -- 만료 스케줄러·대사

CREATE TABLE payment_cancel (
    cancel_id       BIGINT       NOT NULL AUTO_INCREMENT,
    payment_id      BIGINT       NOT NULL,
    cancel_amount   INT          NOT NULL,                       -- 이번에 환불한 금액
    cancel_reason   VARCHAR(255) NOT NULL,                       -- 고객 취소 / 업주 거절 / 품절 부분 거절 / 보상 취소
    status          VARCHAR(20)  NOT NULL DEFAULT 'REQUESTED',   -- REQUESTED / DONE / FAILED
    idempotency_key VARCHAR(64)  NOT NULL,                       -- 환불 API 멱등키 (두 번 환불 방지)
    transaction_key VARCHAR(100) NULL,                           -- 토스 취소 거래 키 (응답)
    pg_response     TEXT         NULL,
    canceled_at     DATETIME     NULL,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (cancel_id),
    UNIQUE KEY uk_payment_cancel_idempotency (idempotency_key),
    KEY idx_payment_cancel_payment (payment_id),
    CONSTRAINT fk_payment_cancel_payment FOREIGN KEY (payment_id) REFERENCES payment (payment_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;