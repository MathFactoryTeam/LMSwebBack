-- 강의 화면을 보고 있던 시간(초). 재생하지 않고 열어만 둔 학생도 기록하므로 재생 시각은 비어 있을 수 있다
ALTER TABLE lecture_watch ADD stay_seconds NUMBER(10) DEFAULT 0 NOT NULL;
ALTER TABLE lecture_watch ADD last_stay_at TIMESTAMP;
ALTER TABLE lecture_watch MODIFY last_played_at NULL;
