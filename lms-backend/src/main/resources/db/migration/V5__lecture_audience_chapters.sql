-- 강의를 볼 학생 고르기, 강의 타임라인(구간), 강의 영상 시점 질문

-- 1 이면 반 학생 모두, 0 이면 lecture_student 에 있는 학생만 본다
ALTER TABLE lecture ADD target_all NUMBER(1) DEFAULT 1 NOT NULL;

CREATE TABLE lecture_student (
    lecture_id NUMBER(19) NOT NULL,
    student_id NUMBER(19) NOT NULL,
    CONSTRAINT pk_lecture_student PRIMARY KEY (lecture_id, student_id),
    CONSTRAINT fk_lecture_student_lecture FOREIGN KEY (lecture_id) REFERENCES lecture (lecture_id),
    CONSTRAINT fk_lecture_student_member FOREIGN KEY (student_id) REFERENCES member (member_id)
);
CREATE INDEX ix_lecture_student_member ON lecture_student (student_id);

-- 타임라인: 영상 몇 초부터 어떤 내용인지 (예: 200초 "예제 1")
CREATE TABLE lecture_chapter (
    lecture_id    NUMBER(19) NOT NULL,
    start_seconds NUMBER(10) NOT NULL,
    title         VARCHAR2(100 CHAR) NOT NULL,
    CONSTRAINT fk_lecture_chapter_lecture FOREIGN KEY (lecture_id) REFERENCES lecture (lecture_id)
);
CREATE INDEX ix_lecture_chapter_lecture ON lecture_chapter (lecture_id);

-- 강의를 보다가 올린 질문: 어느 강의의 몇 초 부분인지 (시점 없이 강의 전체에 대한 질문도 된다)
ALTER TABLE question ADD lecture_id NUMBER(19);
ALTER TABLE question ADD video_seconds NUMBER(10);
ALTER TABLE question ADD CONSTRAINT fk_question_lecture FOREIGN KEY (lecture_id) REFERENCES lecture (lecture_id);
CREATE INDEX ix_question_lecture ON question (lecture_id);
