-- 학생이 답변을 처음 확인한 시각. 선생님 화면에 확인 여부를 보여 준다.
ALTER TABLE answer ADD seen_at TIMESTAMP;
-- 이 기능이 생기기 전에 단 답변은 확인 여부를 알 수 없다 (0 = 기록 없음, 1 = 기록함)
ALTER TABLE answer ADD seen_tracked NUMBER(1) DEFAULT 0 NOT NULL;
ALTER TABLE answer ADD CONSTRAINT ck_answer_seen_tracked CHECK (seen_tracked IN (0, 1));
