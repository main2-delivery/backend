-- V23: 고객 행동 로그 (DUDU-69). 이탈 예측·자주 가는 가게 분석용
-- AOP(@UserActivity)가 1초마다 묶어서 넣음. 많이 쌓이는 기록용이라 외래 키 없음
CREATE TABLE user_activity_log (
    log_id        BIGINT       NOT NULL AUTO_INCREMENT,
    user_id       BIGINT       NOT NULL,
    activity_type VARCHAR(40)  NOT NULL,          -- STORE_VIEW, SEARCH, PAYMENT_FAIL ...
    target_id     BIGINT       NULL,              -- 가게·주문·주소 id (행동 종류에 따라)
    detail        VARCHAR(500) NULL,              -- 검색어, 바꾼 설정값, 실패 에러 코드 등
    occurred_at   DATETIME(3)  NOT NULL,
    PRIMARY KEY (log_id),
    KEY idx_activity_user_time (user_id, occurred_at),       -- 사용자별 최근 행동 (이탈 특징 계산)
    KEY idx_activity_type_time (activity_type, occurred_at)  -- 행동 종류별 기간 집계
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;