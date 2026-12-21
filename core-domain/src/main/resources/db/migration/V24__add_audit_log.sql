-- V24: 감사 로그 (DUDU-69). 누가·언제·무엇을 바꿨나 (성공·실패 모두)
CREATE TABLE audit_log (
    log_id      BIGINT        NOT NULL AUTO_INCREMENT,
    actor_id    BIGINT        NULL,                -- SYSTEM이면 NULL
    actor_role  VARCHAR(20)   NOT NULL,            -- CUSTOMER / OWNER / ADMIN / SYSTEM
    action      VARCHAR(50)   NOT NULL,            -- MENU_PRICE_CHANGE, ORDER_ACCEPT ...
    target_type VARCHAR(30)   NOT NULL,            -- MENU, STORE, ORDER ...
    target_id   BIGINT        NULL,
    store_id    BIGINT        NULL,                -- 업주가 자기 가게 로그만 보게 할 때 기준
    detail      VARCHAR(2000) NULL,                -- 요청값(변경 후)
    success     TINYINT(1)    NOT NULL,
    error_code  VARCHAR(60)   NULL,
    occurred_at DATETIME(3)   NOT NULL,
    PRIMARY KEY (log_id),
    KEY idx_audit_store_time (store_id, occurred_at),
    KEY idx_audit_target (target_type, target_id, occurred_at),
    KEY idx_audit_actor (actor_role, actor_id, occurred_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;