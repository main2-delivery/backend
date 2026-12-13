-- V2: 재료 삭제를 "표시"로 (이력·레시피가 가리키는 재료를 지우지 않기 위해)
--   deleted_at  : NULL 이면 사용 중, 값이 있으면 삭제됨 (삭제 시각)
--   active_name : 사용 중이면 name, 삭제됐으면 NULL 이 되는 생성 칼럼 (MySQL 이 자동 계산, 직접 넣지 않음)
--                 UNIQUE 는 NULL 을 여러 개 허용 → "사용 중인 재료끼리만" 이름이 겹치지 않음
--                 → 삭제한 재료와 같은 이름으로 다시 등록 가능
ALTER TABLE ingredient
    ADD COLUMN deleted_at  DATETIME    NULL,
    ADD COLUMN active_name VARCHAR(50) GENERATED ALWAYS AS (IF(deleted_at IS NULL, name, NULL)) VIRTUAL,
    DROP INDEX uk_ingredient_name,
    ADD UNIQUE KEY uk_ingredient_active_name (active_name);