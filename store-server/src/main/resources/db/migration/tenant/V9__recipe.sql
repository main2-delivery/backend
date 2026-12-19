-- V9: 레시피 (C2)
--   recipe_item : "메뉴 1개를 만들 때 이 재료를 이만큼 쓴다" 한 줄
--     quantity  : 메뉴 1개당 사용량. 재료의 기준 단위(g·ml·개) 정수
--   메뉴 하나의 레시피 = 그 메뉴의 줄 전부. 수정은 통째로 바꿈 (지우고 다시 넣기), 예전 레시피는 남기지 않음
--   (주문 취소 때 되돌릴 양은 레시피가 아니라 원장의 그 주문 차감 기록으로 계산 → 레시피가 바뀌어도 정확)
--   PK (menu_id, ingredient_id) : 한 메뉴에 같은 재료가 두 줄 들어가지 않게 DB 가 막음
--   idx_recipe_item_ingredient   : "이 재료를 쓰는 메뉴가 있나" (재료 삭제 막기) 를 빠르게
CREATE TABLE recipe_item (
    menu_id       BIGINT   NOT NULL,
    ingredient_id BIGINT   NOT NULL,
    quantity      BIGINT   NOT NULL,
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (menu_id, ingredient_id),
    KEY idx_recipe_item_ingredient (ingredient_id),
    CONSTRAINT fk_recipe_item_menu FOREIGN KEY (menu_id) REFERENCES menu (menu_id),
    CONSTRAINT fk_recipe_item_ingredient FOREIGN KEY (ingredient_id) REFERENCES ingredient (ingredient_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;