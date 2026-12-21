-- V28: 관리자 행동 로그 조회 - 조건 없이 기간만으로 볼 때 (#53)
-- 끝에 PK(log_id)가 자동으로 붙어 (occurred_at, log_id) 순서 → ORDER BY occurred_at DESC, log_id DESC 와 그대로 맞음
-- 사용자·종류 조건이 있을 때는 기존 idx_activity_user_time, idx_activity_type_time 이 같은 순서라 그걸 씀
ALTER TABLE user_activity_log ADD KEY idx_activity_time (occurred_at);
