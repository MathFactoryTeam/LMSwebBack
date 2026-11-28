package com.academy.lms.global.access;

import com.academy.lms.classroom.Classroom;
import com.academy.lms.classroom.ClassroomRepository;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.homework.Homework;
import com.academy.lms.homework.HomeworkRepository;
import com.academy.lms.question.Question;
import com.academy.lms.question.QuestionRepository;
import com.academy.lms.submission.Submission;
import com.academy.lms.submission.SubmissionRepository;
import java.time.LocalDateTime;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 소유권 검사를 한 곳에 모은다. 역할 확인만으로는 학생 A가 ID만 바꿔 학생 B의 데이터를 볼 수 있다(IDOR).
 * 실패하면 대상이 있는지조차 알 수 없도록 403 대신 404를 돌려준다.
 */
@Component
@Transactional(readOnly = true)
public class AccessGuard {

    private final ClassroomRepository classroomRepository;
    private final HomeworkRepository homeworkRepository;
    private final SubmissionRepository submissionRepository;
    private final QuestionRepository questionRepository;
    private final ReadAccess readAccess;

    public AccessGuard(ClassroomRepository classroomRepository, HomeworkRepository homeworkRepository,
                       SubmissionRepository submissionRepository, QuestionRepository questionRepository,
                       ReadAccess readAccess) {
        this.classroomRepository = classroomRepository;
        this.homeworkRepository = homeworkRepository;
        this.submissionRepository = submissionRepository;
        this.questionRepository = questionRepository;
        this.readAccess = readAccess;
    }

    /** 담당 선생님(또는 관리자)만 */
    public Classroom ownedClassroom(Long classroomId, AuthMember me) {
        Classroom classroom = classroomRepository.findById(classroomId).orElseThrow(AccessGuard::notFound);
        if (owns(classroom, me)) {
            return classroom;
        }
        throw notFound();
    }

    /** 담당 선생님, 관리자, 수강 학생 */
    public Classroom accessibleClassroom(Long classroomId, AuthMember me) {
        Classroom classroom = classroomRepository.findById(classroomId).orElseThrow(AccessGuard::notFound);
        if (owns(classroom, me) || isEnrolledStudent(classroom, me)) {
            return classroom;
        }
        throw notFound();
    }

    public Homework ownedHomework(Long homeworkId, AuthMember me) {
        Homework homework = homeworkRepository.findWithClassroomById(homeworkId).orElseThrow(AccessGuard::notFound);
        if (owns(homework.getClassroom(), me)) {
            return homework;
        }
        throw notFound();
    }

    /** 학생에게는 공개 시각이 지난 숙제만 보인다 */
    public Homework accessibleHomework(Long homeworkId, AuthMember me, LocalDateTime now) {
        Homework homework = homeworkRepository.findWithClassroomById(homeworkId).orElseThrow(AccessGuard::notFound);
        if (owns(homework.getClassroom(), me)) {
            return homework;
        }
        if (isEnrolledStudent(homework.getClassroom(), me) && homework.isPublished(now)) {
            return homework;
        }
        throw notFound();
    }

    /** 제출 API 전용: 수강 중인 학생이고 숙제가 공개된 경우만 */
    public Homework studentHomework(Long homeworkId, AuthMember me, LocalDateTime now) {
        if (!me.isStudent()) {
            throw notFound();
        }
        Homework homework = homeworkRepository.findWithClassroomById(homeworkId).orElseThrow(AccessGuard::notFound);
        if (isEnrolledStudent(homework.getClassroom(), me) && homework.isPublished(now)) {
            return homework;
        }
        throw notFound();
    }

    /** 제출물은 그 반 담당 선생님(또는 관리자)만 본다. 학생 본인은 숙제 ID로 자기 제출만 조회한다 */
    public Submission ownedSubmission(Long submissionId, AuthMember me) {
        Submission submission = submissionRepository.findDetailById(submissionId).orElseThrow(AccessGuard::notFound);
        if (owns(submission.getHomework().getClassroom(), me)) {
            return submission;
        }
        throw notFound();
    }

    /** 담당 선생님(관리자) 또는 제출한 학생 본인. 학생이 피드백 알림을 눌렀을 때 쓴다 */
    public Submission readableSubmission(Long submissionId, AuthMember me) {
        Submission submission = submissionRepository.findDetailById(submissionId).orElseThrow(AccessGuard::notFound);
        Classroom classroom = submission.getHomework().getClassroom();
        boolean author = !classroom.isDeleted() && me.isStudent() && submission.getStudent().getId().equals(me.id());
        if (owns(classroom, me) || author) {
            return submission;
        }
        throw notFound();
    }

    /** 담당 선생님, 관리자, 질문 작성 학생 */
    public Question readableQuestion(Long questionId, AuthMember me) {
        Question question = questionRepository.findDetailById(questionId).orElseThrow(AccessGuard::notFound);
        boolean author = !question.getClassroom().isDeleted() && me.isStudent() && question.isAskedBy(me.id());
        if (owns(question.getClassroom(), me) || author) {
            return question;
        }
        throw notFound();
    }

    public Question ownedQuestion(Long questionId, AuthMember me) {
        Question question = questionRepository.findDetailById(questionId).orElseThrow(AccessGuard::notFound);
        if (owns(question.getClassroom(), me)) {
            return question;
        }
        throw notFound();
    }

    /** 삭제된 반은 담당 선생님에게도 없는 것으로 취급한다 */
    private boolean owns(Classroom classroom, AuthMember me) {
        return !classroom.isDeleted() && (me.isAdmin() || (me.isTeacher() && classroom.isTaughtBy(me.id())));
    }

    private boolean isEnrolledStudent(Classroom classroom, AuthMember me) {
        return !classroom.isDeleted() && me.isStudent() && readAccess.isEnrolled(classroom.getId(), me.id());
    }

    private static BusinessException notFound() {
        return new BusinessException(ErrorCode.NOT_FOUND);
    }
}
