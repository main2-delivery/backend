-- V3: 점주가 추가하는 재료 커스텀 항목의 "정의" 표
--   실제 값은 ingredient 표의 cf_{custom_column_id} 컬럼에 저장 (항목 추가 시 ALTER TABLE)
--   label : 점주가 붙인 이름 (화면 표시용 데이터일 뿐, SQL 컬럼 이름으로 쓰지 않음)
--   type  : TEXT / NUMBER / DATE  (Java enum CustomColumnType 이름)
--   unit  : NUMBER 일 때만, 단위 코드 (Java enum CustomUnit 이름). 표시용, 계산에 쓰지 않음
CREATE TABLE custom_column (
    custom_column_id BIGINT      NOT NULL AUTO_INCREMENT,
    label            VARCHAR(30) NOT NULL,
    type             VARCHAR(10) NOT NULL,
    unit             VARCHAR(20) NULL,
    created_at       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (custom_column_id),
    UNIQUE KEY uk_custom_column_label (label)
);