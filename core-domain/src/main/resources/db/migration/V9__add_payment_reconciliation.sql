-- V9: 결제 대사 결과 (불일치 1건 = 1행, 발견 → 확인 → 해결 추적) (#103)
CREATE TABLE payment_reconciliation (
    reconciliation_id BIGINT       NOT NULL AUTO_INCREMENT,
    type              VARCHAR(30)  NOT NULL,                  -- 불일치 종류 (REFUND_MISSING 등)
    payment_id        BIGINT       NOT NULL,
    order_id          BIGINT       NOT NULL,
    detail            VARCHAR(255) NOT NULL,                  -- 마지막으로 발견됐을 때 상태·금액
    status            VARCHAR(20)  NOT NULL DEFAULT 'OPEN',   -- OPEN / ACKNOWLEDGED / RESOLVED
    note              VARCHAR(255) NULL,                      -- 사람이 확인하고 남긴 메모
    detected_at       DATETIME     NOT NULL,                  -- 처음 발견
    last_seen_at      DATETIME     NOT NULL,                  -- 마지막 발견
    resolved_at       DATETIME     NULL,                      -- 더 이상 안 나온 시각
    open_key          VARCHAR(60)  NULL,                      -- 미해결일 때만 'type:paymentId', 해결되면 NULL
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (reconciliation_id),
    UNIQUE KEY uk_reconciliation_open (open_key),             -- 같은 불일치가 미해결로 두 번 생기지 않게 (NULL은 여러 개 허용)
    KEY idx_reconciliation_status (status, detected_at),      -- 미해결 목록
    CONSTRAINT fk_reconciliation_payment FOREIGN KEY (payment_id) REFERENCES payment (payment_id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;