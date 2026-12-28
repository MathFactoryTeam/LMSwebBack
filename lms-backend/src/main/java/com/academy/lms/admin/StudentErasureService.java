package com.academy.lms.admin;

import com.academy.lms.admin.AdminDtos.AdminStudentPage;
import com.academy.lms.admin.AdminDtos.AdminStudentRow;
import com.academy.lms.admin.AdminDtos.ErasureResult;
import com.academy.lms.global.cache.AfterCommit;
import com.academy.lms.global.cache.HotCaches;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.member.Member;
import com.academy.lms.member.MemberRepository;
import com.academy.lms.member.Role;
import com.academy.lms.storage.FileStorage;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 전용: 학생 기록 말소.
 * 한 트랜잭션에서 학생과 연결된 행을 모두 지우고, 커밋된 뒤에 S3 사진을 지운다.
 * (사진을 먼저 지웠는데 DB 삭제가 실패하면 기록만 남고 사진이 사라지므로 순서를 이렇게 둔다)
 */
@Service
public class StudentErasureService {

    private static final Logger log = LoggerFactory.getLogger(StudentErasureService.class);
    private static final int PAGE_SIZE = 50;

    private final EntityManager em;
    private final MemberRepository memberRepository;
    private final FileStorage storage;
    private final HotCaches caches;

    public StudentErasureService(EntityManager em, MemberRepository memberRepository, FileStorage storage,
                                 HotCaches caches) {
        this.em = em;
        this.memberRepository = memberRepository;
        this.storage = storage;
        this.caches = caches;
    }

    @Transactional(readOnly = true)
    public AdminStudentPage search(String query) {
        String keyword = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        String pattern = "%" + keyword.replace("\\", "").replace("%", "").replace("_", "") + "%";
        List<Member> found = memberRepository.searchStudents(Role.STUDENT, pattern, PageRequest.of(0, PAGE_SIZE + 1));
        boolean hasMore = found.size() > PAGE_SIZE;
        List<Member> page = hasMore ? found.subList(0, PAGE_SIZE) : found;

        Map<Long, List<String>> classrooms = new LinkedHashMap<>();
        if (!page.isEmpty()) {
            List<Object[]> rows = em.createQuery("""
                            select e.student.id, e.classroom.name from Enrollment e
                            where e.student.id in :ids and e.classroom.deletedAt is null
                            order by e.classroom.name""", Object[].class)
                    .setParameter("ids", page.stream().map(Member::getId).toList())
                    .getResultList();
            for (Object[] row : rows) {
                classrooms.computeIfAbsent((Long) row[0], id -> new ArrayList<>()).add((String) row[1]);
            }
        }
        List<AdminStudentRow> items = page.stream()
                .map(m -> new AdminStudentRow(m.getId(), m.getLoginId(), m.getName(), m.getCreatedAt(),
                        classrooms.getOrDefault(m.getId(), List.of())))
                .toList();
        return new AdminStudentPage(items, hasMore);
    }

    @Transactional
    public ErasureResult erase(Long studentId, String confirmLoginId, AuthMember admin) {
        if (!admin.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        Member student = memberRepository.findById(studentId)
                .filter(m -> m.getRole() == Role.STUDENT)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
        if (confirmLoginId == null || !student.getLoginId().equals(confirmLoginId.strip())) {
            throw new BusinessException(ErrorCode.ERASE_CONFIRM_MISMATCH);
        }
        String loginId = student.getLoginId();
        em.flush();

        @SuppressWarnings("unchecked")
        List<String> photoKeys = em.createNativeQuery("""
                        select f.s3_key from submission_file f
                        join submission s on s.submission_id = f.submission_id
                        where s.student_id = :sid""")
                .setParameter("sid", studentId)
                .getResultList();

        // 학생이 받은 알림 + 선생님이 받은 알림 중 이 학생의 제출/질문/가입 요청을 가리키는 것 (학생 이름이 들어 있다)
        int notifications = exec("""
                delete from notification
                where recipient_id = :sid
                   or (target_type = 'SUBMISSION'
                       and target_id in (select submission_id from submission where student_id = :sid))
                   or (target_type = 'QUESTION'
                       and target_id in (select question_id from question where student_id = :sid))
                   or (target_type = 'SIGNUP_REQUEST'
                       and target_id in (select request_id from signup_request
                                         where member_id = :sid or login_id = :loginId))""", studentId, loginId);
        exec("delete from feedback where submission_id in (select submission_id from submission where student_id = :sid)",
                studentId, null);
        exec("delete from submission_file where submission_id in (select submission_id from submission where student_id = :sid)",
                studentId, null);
        int submissions = exec("delete from submission where student_id = :sid", studentId, null);
        exec("delete from answer where question_id in (select question_id from question where student_id = :sid)",
                studentId, null);
        int questions = exec("delete from question where student_id = :sid", studentId, null);
        exec("delete from class_enrollment where student_id = :sid", studentId, null);
        exec("delete from lecture_student where student_id = :sid", studentId, null);
        exec("delete from lecture_watch where student_id = :sid", studentId, null);
        exec("delete from chat_usage where member_id = :sid", studentId, null);
        exec("delete from student_note where student_id = :sid", studentId, null);
        exec("delete from signup_request where member_id = :sid or login_id = :loginId", studentId, loginId);
        exec("delete from member where member_id = :sid", studentId, null);
        em.clear();

        caches.onStudentErased(studentId);
        AfterCommit.run(() -> deletePhotos(studentId, photoKeys));
        // 누가 지웠는지만 남긴다. 이름 같은 개인정보는 로그에 남기지 않는다
        log.info("학생 기록 말소: studentId={} adminId={} 제출={} 사진={} 질문={} 알림={}",
                studentId, admin.id(), submissions, photoKeys.size(), questions, notifications);
        return new ErasureResult(submissions, photoKeys.size(), questions, notifications);
    }

    private int exec(String sql, Long studentId, String loginId) {
        var query = em.createNativeQuery(sql).setParameter("sid", studentId);
        if (loginId != null) {
            query.setParameter("loginId", loginId);
        }
        return query.executeUpdate();
    }

    private void deletePhotos(Long studentId, List<String> keys) {
        int failed = 0;
        for (String key : keys) {
            try {
                storage.delete(key);
            } catch (RuntimeException e) {
                failed++;
            }
        }
        if (failed > 0) {
            log.warn("학생 기록 말소 후 사진 삭제 실패: studentId={} 실패={}/{} (S3 콘솔에서 확인 필요)",
                    studentId, failed, keys.size());
        }
    }
}
