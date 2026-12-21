-- V18: 알림센터를 주문 알림 전용에서 종류별 알림으로 넓힘 (공통 발송)
-- type: ORDER / REVIEW / COUPON / TIMEDEAL, target_id: 누르면 이동할 대상 번호
-- 주문이 없는 알림(쿠폰·타임딜)도 저장하려고 order_id, status를 NULL 가능으로 바꿈
ALTER TABLE notification
    ADD COLUMN type      VARCHAR(20) NOT NULL DEFAULT 'ORDER' AFTER user_id,
    ADD COLUMN target_id BIGINT      NULL                     AFTER type,
    MODIFY COLUMN order_id BIGINT      NULL,
    MODIFY COLUMN status   VARCHAR(20) NULL;

-- 이미 있던 주문 알림은 대상 번호 = 주문 번호
UPDATE notification SET target_id = order_id WHERE type = 'ORDER';
