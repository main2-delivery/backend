-- 알림 수신 설정 + 프로필 이모지
-- 혜택(광고성) 알림은 정보통신망법상 동의한 사람에게만 → 기본값 FALSE
ALTER TABLE `user`
    ADD COLUMN order_push        BOOLEAN     NOT NULL DEFAULT TRUE  COMMENT '주문·배달현황 알림',
    ADD COLUMN review_push       BOOLEAN     NOT NULL DEFAULT TRUE  COMMENT '리뷰 작성 요청 알림',
    ADD COLUMN marketing_push    BOOLEAN     NOT NULL DEFAULT FALSE COMMENT '혜택(광고성) 알림 수신 동의',
    ADD COLUMN marketing_push_at DATETIME    NULL                   COMMENT '혜택 알림 동의·철회 시각',
    ADD COLUMN night_push        BOOLEAN     NOT NULL DEFAULT FALSE COMMENT '야간(21~08시) 혜택 알림 수신 동의',
    ADD COLUMN night_push_at     DATETIME    NULL                   COMMENT '야간 동의·철회 시각',
    ADD COLUMN profile_emoji     VARCHAR(16) NULL                   COMMENT '프로필 이모지 (없으면 앱 기본)';