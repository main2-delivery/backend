-- V5: 거래처 + 재료-거래처 연결 (B2)
--   supplier            : 재료를 사 오는 곳. 삭제는 표시(deleted_at) → 발주서·입고가 계속 가리킬 수 있게
--     active_name       : 사용 중이면 name, 삭제됐으면 NULL (V2 재료와 같은 방법) → 사용 중인 거래처끼리만 이름 UNIQUE
--   ingredient_supplier : "이 재료를 이 거래처에서 이렇게 산다"
--     pack_name         : 포장 이름 (포대, 박스, 봉)
--     pack_qty          : 포장 1개 = 기준 단위(g·ml·개) 몇
--     pack_price        : 포장 1개 지금 가격 (원). 바뀌면 덮어씀 (발주서 품목에 당시 값이 복사되고, 실제 산 금액은 입고에 남음)
--     is_default        : 기본 거래처
--     default_key       : 기본이면 ingredient_id, 아니면 NULL → UNIQUE 로 "재료당 기본은 하나"를 DB 가 막음
CREATE TABLE supplier (
    supplier_id  BIGINT       NOT NULL AUTO_INCREMENT,
    name         VARCHAR(50)  NOT NULL,
    phone        VARCHAR(20)  NULL,
    manager_name VARCHAR(30)  NULL,
    memo         VARCHAR(255) NULL,
    created_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    deleted_at   DATETIME     NULL,
    active_name  VARCHAR(50)  GENERATED ALWAYS AS (IF(deleted_at IS NULL, name, NULL)) VIRTUAL,
    PRIMARY KEY (supplier_id),
    UNIQUE KEY uk_supplier_active_name (active_name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE ingredient_supplier (
    ingredient_supplier_id BIGINT      NOT NULL AUTO_INCREMENT,
    ingredient_id          BIGINT      NOT NULL,
    supplier_id            BIGINT      NOT NULL,
    pack_name              VARCHAR(10) NOT NULL,
    pack_qty               BIGINT      NOT NULL,
    pack_price             BIGINT      NOT NULL,
    is_default             TINYINT(1)  NOT NULL DEFAULT 0,
    default_key            BIGINT      GENERATED ALWAYS AS (IF(is_default = 1, ingredient_id, NULL)) VIRTUAL,
    created_at             DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (ingredient_supplier_id),
    UNIQUE KEY uk_ingredient_supplier (ingredient_id, supplier_id),
    UNIQUE KEY uk_ingredient_supplier_default (default_key),
    KEY idx_ingredient_supplier_supplier (supplier_id),
    CONSTRAINT fk_ingredient_supplier_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id),
    CONSTRAINT fk_ingredient_supplier_supplier FOREIGN KEY (supplier_id) REFERENCES supplier (supplier_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
