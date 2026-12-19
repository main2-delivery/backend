-- V8: 배달 앱 메뉴 복사본 (C1)
--   menu        : 업주 서버 메뉴 중 레시피에 필요한 것만 (번호·이름·가격·삭제)
--     menu_id   : 원본 메뉴 번호 그대로 (자동 증가 아님) → 주문 이벤트의 menuId 로 바로 찾음
--     deleted_at: 원본이 삭제되면 표시만 (레시피·이력은 남기고 화면에서 숨김)
--     occurred_at: 마지막으로 반영한 변경 시각 (UTC). 이보다 옛날 이벤트가 늦게 오면 무시
--     synced_at : 이 줄이 마지막으로 바뀐 시각 (확인용)
CREATE TABLE menu (
    menu_id     BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    price       INT          NULL,
    deleted_at  DATETIME(6)  NULL,
    occurred_at DATETIME(6)  NOT NULL,
    synced_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (menu_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;