package com.academy.lms.submission;

import com.academy.lms.classroom.Enrollment;
import com.academy.lms.classroom.EnrollmentRepository;
import com.academy.lms.global.access.AccessGuard;
import com.academy.lms.global.cache.HotCaches;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.homework.Homework;
import com.academy.lms.member.Member;
import com.academy.lms.member.MemberRepository;
import com.academy.lms.notification.EmailPolicy;
import com.academy.lms.notification.NotificationService;
import com.academy.lms.notification.NotificationType;
import com.academy.lms.notification.TargetType;
import com.academy.lms.submission.SubmissionDtos.FeedbackRequest;
import com.academy.lms.submission.SubmissionDtos.FeedbackView;
import com.academy.lms.submission.SubmissionDtos.SubmissionRow;
import com.academy.lms.submission.SubmissionDtos.SubmissionView;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 선생님의 제출 확인과 피드백 */
@Service
@Transactional
public class ReviewService {

    private final AccessGuard guard;
    private final EnrollmentRepository enrollmentRepository;
    private final SubmissionRepository submissionRepository;
    private final SubmissionFileRepository fileRepository;
    private final FeedbackRepository feedbackRepository;
    private final MemberRepository memberRepository;
    private final SubmissionViewAssembler assembler;
    private final NotificationService notificationService;
    private final HotCaches caches;

    public ReviewService(AccessGuard guard, EnrollmentRepository enrollmentRepository,
                         SubmissionRepository submissionRepository, SubmissionFileRepository fileRepository,
                         FeedbackRepository feedbackRepository, MemberRepository memberRepository,
                         SubmissionViewAssembler assembler, NotificationService notificationService,
                         HotCaches caches) {
        this.guard = guard;
        this.enrollmentRepository = enrollmentRepository;
        this.submissionRepository = submissionRepository;
        this.fileRepository = fileRepository;
        this.feedbackRepository = feedbackRepository;
        this.memberRepository = memberRepository;
        this.assembler = assembler;
        this.notificationService = notificationService;
        this.caches = caches;
    }

    /** 반 학생 전원의 제출 현황. 쿼리 4번으로 끝나도록 한 번에 모아서 붙인다 */
    @Transactional(readOnly = true)
    public List<SubmissionRow> listForHomework(Long homeworkId, AuthMember me) {
        Homework homework = guard.ownedHomework(homeworkId, me);
        List<Enrollment> enrollments = enrollmentRepository.findWithStudentByClassroomId(
                homework.getClassroom().getId());
        Map<Long, Submission> byStudent = submissionRepository.findByHomeworkId(homeworkId).stream()
                .collect(Collectors.toMap(s -> s.getStudent().getId(), Function.identity()));
        List<Long> submissionIds = byStudent.values().stream().map(Submission::getId).toList();

        Map<Long, Long> photoCounts = submissionIds.isEmpty() ? Map.of()
                : fileRepository.countGroupedBySubmission(submissionIds, FileStatus.UPLOADED).stream()
                .collect(Collectors.toMap(FileCount::submissionId, FileCount::count));
        Map<Long, Feedback> feedbacks = submissionIds.isEmpty() ? Map.of()
                : feedbackRepository.findBySubmissionIdIn(submissionIds).stream()
                .collect(Collectors.toMap(f -> f.getSubmission().getId(), Function.identity()));

        return enrollments.stream().map(enrollment -> {
            Member student = enrollment.getStudent();
            Submission submission = byStudent.get(student.getId());
            if (submission == null) {
                return new SubmissionRow(student.getId(), student.getName(), null, "NOT_SUBMITTED",
                        null, false, 0, null);
            }
            Feedback feedback = feedbacks.get(submission.getId());
            return new SubmissionRow(student.getId(), student.getName(), submission.getId(),
                    submission.displayStatus(), submission.getSubmittedAt(), submission.isLate(),
                    photoCounts.getOrDefault(submission.getId(), 0L),
                    feedback == null ? null : feedback.getScore());
        }).toList();
    }

    @Transactional(readOnly = true)
    public SubmissionView detail(Long submissionId, AuthMember me) {
        Submission submission = guard.readableSubmission(submissionId, me);
        if (!submission.isVisibleToTeacher()) {
            throw new BusinessException(ErrorCode.SUBMISSION_NOT_READY);
        }
        return assembler.assemble(submission, List.of());
    }

    /** 피드백은 제출당 하나. 다시 저장하면 수정된다. 학생에게는 사이트 알림만 간다 */
    public FeedbackView saveFeedback(Long submissionId, FeedbackRequest request, AuthMember me) {
        Submission submission = guard.ownedSubmission(submissionId, me);
        if (!submission.isVisibleToTeacher()) {
            throw new BusinessException(ErrorCode.SUBMISSION_NOT_READY);
        }
        Member teacher = memberRepository.findById(me.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        String content = request.content().strip();

        Optional<Feedback> existing = feedbackRepository.findBySubmissionId(submissionId);
        Feedback feedback;
        if (existing.isPresent()) {
            feedback = existing.get();
            feedback.update(teacher, content, request.score());
        } else {
            feedback = feedbackRepository.save(new Feedback(submission, teacher, content, request.score()));
        }
        submission.markReviewed();
        // 여기서 반영해야 수정 시각이 응답에 들어가고, 동시 수정 충돌(@Version)도 이 요청 안에서 드러난다
        feedbackRepository.flush();

        caches.onSubmissionChanged(submission.getHomework().getId(), submission.getStudent().getId());

        String verb = existing.isPresent() ? "수정되었습니다" : "도착했습니다";
        notificationService.notify(submission.getStudent().getId(), NotificationType.FEEDBACK_CREATED,
                TargetType.SUBMISSION, submission.getId(),
                "'%s' 숙제의 피드백이 %s.".formatted(submission.getHomework().getTitle(), verb), EmailPolicy.NONE);

        return new FeedbackView(teacher.getName(), feedback.getContent(), feedback.getScore(),
                feedback.getUpdatedAt());
    }
}
