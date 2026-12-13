-- V1: 매장 관리 시스템에 가입한 가게 목록 (공통 스키마 ddip_saas)
--   store_id    : 배달 플랫폼의 가게 ID. 매장 스키마 이름(ddip_store_{store_id})도 이걸로 만듦
--   owner_id    : 가게 주인(점주) ID. 요청마다 "토큰의 점주 = 이 값"인지 확인하는 데 씀
--   schema_name : 이 가게의 매장 스키마 이름
--   status      : ACTIVE(사용 중) / CANCELED(해지)
CREATE TABLE tenant (
    store_id    BIGINT      NOT NULL,
    owner_id    BIGINT      NOT NULL,
    schema_name VARCHAR(64) NOT NULL,
    status      VARCHAR(20) NOT NULL,
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (store_id),
    UNIQUE KEY uk_tenant_schema_name (schema_name),
    KEY idx_tenant_owner (owner_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;