-- V31: 로봇 거점·배차 당시 상태 기록 (DUDU-128)
-- 1) hub: 로봇이 돌아가 충전하는 거점. 시연 지역(명학역)에 1곳 (차도 로봇은 DUDU-129에서 없앰)
-- 2) robot.home_hub_id: 로봇의 소속 거점. 배터리가 기준 밑이면 여기로 복귀해 충전 (NULL이면 제자리 충전)
--    상태 값 RETURNING(거점 복귀 중) / CHARGING(거점 충전 중) 추가는 VARCHAR라 컬럼 변경 없음
-- 3) dispatch_attempt: 배차 당시 배터리·날씨 → 학습 배차(ML_HUNGARIAN)의 입력. 기존 행은 NULL(모름)

CREATE TABLE hub (
    hub_id      BIGINT        NOT NULL AUTO_INCREMENT,
    name        VARCHAR(30)   NOT NULL,                       -- 화면 표시용 (명학역 거점)
    lat         DECIMAL(10,7) NOT NULL,
    lng         DECIMAL(10,7) NOT NULL,
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (hub_id),
    UNIQUE KEY uk_hub_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

INSERT INTO hub (name, lat, lng) VALUES
    ('명학역 거점', 37.3850000, 126.9360000);   -- 로봇 10대 시작 위치 가운데

ALTER TABLE robot
    ADD COLUMN home_hub_id BIGINT NULL AFTER battery,
    ADD CONSTRAINT fk_robot_home_hub FOREIGN KEY (home_hub_id) REFERENCES hub (hub_id);

-- 로봇 전부 명학역 거점 소속
UPDATE robot SET home_hub_id = (SELECT hub_id FROM hub WHERE name = '명학역 거점');

ALTER TABLE dispatch_attempt
    ADD COLUMN robot_battery INT         NULL AFTER dispatch_method,   -- 배차 명령 당시 배터리 %
    ADD COLUMN weather       VARCHAR(20) NULL AFTER robot_battery;     -- CLEAR / RAIN / SNOW / STORM
