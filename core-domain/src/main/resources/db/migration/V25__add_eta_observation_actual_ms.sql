-- V25: 도착 예측 실제 시간을 ms로도 기록 (DUDU-41)
-- actual_seconds(INT, 배속 기준 초)는 1초 = 실제 20초라 너무 거칠어서 밀리초 값을 같이 남김
ALTER TABLE eta_observation
    ADD COLUMN actual_ms BIGINT NULL AFTER actual_seconds;