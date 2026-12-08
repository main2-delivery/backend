-- V12: 배차 기록·동시 배정 방지 (DUDU-37)
-- dispatch_distance_m : 배정할 때 로봇 → 가게 직선거리(m). 배차 전략 Before/After 비교 기준 (Sprint 3 헝가리안·비용식)
--                       배정까지 걸린 시간은 assigned_at - created_at 으로 계산
-- version             : 낙관적 락. 같은 배달을 스케줄러와 수동 API가 동시에 배정하면 늦게 커밋한 쪽이 실패

ALTER TABLE delivery
    ADD COLUMN dispatch_distance_m INT    NULL               AFTER robot_id,
    ADD COLUMN version             BIGINT NOT NULL DEFAULT 0 AFTER completed_at;