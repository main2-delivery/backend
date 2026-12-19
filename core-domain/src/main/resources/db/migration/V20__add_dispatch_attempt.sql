-- V20: 배차 시도 이력 (DUDU-111)
-- 배차 명령 1번 = 1줄. 로봇이 거절하면 다음 회차에 다른 로봇으로 다시 시도한 기록이 이어서 쌓임
-- 기록용 테이블이라 외래 키 없이 번호·이름을 복사해 둠 (나중에 로봇 이름이 바뀌어도 당시 기록 그대로)
CREATE TABLE dispatch_attempt (
    attempt_id   BIGINT      NOT NULL AUTO_INCREMENT,
    delivery_id  BIGINT      NOT NULL,
    order_id     BIGINT      NOT NULL,
    robot_id     BIGINT      NOT NULL,
    robot_name   VARCHAR(30) NOT NULL,
    round_no     INT         NOT NULL,                  -- 몇 번째 회차 (1부터)
    result       VARCHAR(20) NOT NULL,                  -- ACCEPTED / REJECTED
    reason       VARCHAR(30) NULL,                      -- 거절 이유 FAULT / LOW_BATTERY / NO_RESPONSE (수락이면 NULL)
    distance_m   INT         NOT NULL,                  -- 로봇 → 가게 직선거리
    attempted_at DATETIME    NOT NULL,
    PRIMARY KEY (attempt_id),
    KEY idx_attempt_order (order_id, attempt_id),        -- 주문별 시도 목록
    KEY idx_attempt_time (attempted_at)                  -- 기간별 통계 (평균 시도 횟수 등)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;