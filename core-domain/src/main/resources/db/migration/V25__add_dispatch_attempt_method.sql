-- V25: 배차 시도에 배차 방식 기록 (DUDU-39). 방식별(NEAREST / HUNGARIAN) 거리·시간 Before/After 비교용
-- 기존 행은 전부 가까운 로봇 방식으로 배차된 것이라 기본값 NEAREST
ALTER TABLE dispatch_attempt
    ADD COLUMN dispatch_method VARCHAR(20) NOT NULL DEFAULT 'NEAREST' AFTER distance_m,
    ADD KEY idx_attempt_method_time (dispatch_method, attempted_at);
