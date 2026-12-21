-- V27: 관리자 표시 (DUDU-53). 업주 계정에 관리자 여부를 두고 관리자 화면(/api/owner/admin/**)만 이 값으로 막음
-- 관리자 계정은 마이그레이션으로 만들지 않음 (공개 레포에 비밀번호가 남지 않게) → 가입 후 SQL로 지정
ALTER TABLE owner
    ADD COLUMN is_admin BOOLEAN NOT NULL DEFAULT FALSE AFTER status;
