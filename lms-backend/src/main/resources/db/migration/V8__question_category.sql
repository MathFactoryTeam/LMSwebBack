-- 질문 종류: 숙제 질문(HOMEWORK), 일반 질문(GENERAL), 고민사항(CONCERN)
ALTER TABLE question ADD category VARCHAR2(20 CHAR) DEFAULT 'GENERAL' NOT NULL;
UPDATE question SET category = 'HOMEWORK' WHERE homework_id IS NOT NULL;
ALTER TABLE question ADD CONSTRAINT ck_question_category CHECK (category IN ('HOMEWORK', 'GENERAL', 'CONCERN'));
