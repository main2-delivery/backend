-- V6: 찜한 가게 (고객 1명이 가게 1곳을 한 번만 찜)
CREATE TABLE favorite_store (
    favorite_id BIGINT   NOT NULL AUTO_INCREMENT,
    user_id     BIGINT   NOT NULL,
    store_id    BIGINT   NOT NULL,
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (favorite_id),
    UNIQUE KEY uk_favorite_user_store (user_id, store_id),   -- 같은 가게 두 번 찜 방지
    KEY idx_favorite_user (user_id, created_at),              -- 내 찜 목록 최신순
    CONSTRAINT fk_favorite_user  FOREIGN KEY (user_id)  REFERENCES `user` (user_id),
    CONSTRAINT fk_favorite_store FOREIGN KEY (store_id) REFERENCES store (store_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;