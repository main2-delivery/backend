-- V1: 재료 (매장 스키마 ddip_store_{storeId} 마다 생성)
--   unit         : g, ml, 개
--   stock        : 현재 수량. 단위 기준 정수 (1.5kg → 1500)
--   safety_stock : 이 아래로 내려가면 부족 표시
CREATE TABLE ingredient (
    ingredient_id BIGINT      NOT NULL AUTO_INCREMENT,
    name          VARCHAR(50) NOT NULL,
    unit          VARCHAR(10) NOT NULL,
    stock         BIGINT      NOT NULL DEFAULT 0,
    safety_stock  BIGINT      NOT NULL DEFAULT 0,
    created_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (ingredient_id),
    UNIQUE KEY uk_ingredient_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;