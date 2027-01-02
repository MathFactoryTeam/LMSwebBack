-- 선생님이 초기화한 비밀번호를 아직 쓰고 있는지 (1 = 초기화한 뒤 학생이 바꾸지 않음). 로그인하면 바꾸라고 안내한다.
ALTER TABLE member ADD password_reset NUMBER(1) DEFAULT 0 NOT NULL;
ALTER TABLE member ADD CONSTRAINT ck_member_password_reset CHECK (password_reset IN (0, 1));
