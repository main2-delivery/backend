-- V8: 주문 알림 기록, 푸시 받을 기기 토큰 (#93)
CREATE TABLE notification (
    notification_id BIGINT       NOT NULL AUTO_INCREMENT,
    user_id         BIGINT       NOT NULL,
    order_id        BIGINT       NOT NULL,
    event_id        VARCHAR(64)  NOT NULL,                     -- 이 알림을 만든 주문 이벤트 번호
    status          VARCHAR(20)  NOT NULL,                     -- 알림 당시 주문 상태 (ACCEPTED 등)
    title           VARCHAR(100) NOT NULL,
    body            VARCHAR(255) NOT NULL,
    is_read         BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (notification_id),
    UNIQUE KEY uk_notification_event (event_id),               -- 같은 이벤트로 알림 두 번 저장 방지
    KEY idx_notification_user (user_id, notification_id),      -- 내 알림 목록 최신순
    CONSTRAINT fk_notification_user  FOREIGN KEY (user_id)  REFERENCES `user` (user_id) ON DELETE CASCADE,
    CONSTRAINT fk_notification_order FOREIGN KEY (order_id) REFERENCES orders (order_id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE user_device (
    device_id  BIGINT       NOT NULL AUTO_INCREMENT,
    user_id    BIGINT       NOT NULL,
    fcm_token  VARCHAR(255) NOT NULL,                          -- 푸시 받을 기기 토큰 (3단계에서 사용)
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (device_id),
    UNIQUE KEY uk_user_device_token (fcm_token),               -- 기기 하나는 한 사람에게만
    KEY idx_user_device_user (user_id),
    CONSTRAINT fk_user_device_user FOREIGN KEY (user_id) REFERENCES `user` (user_id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;