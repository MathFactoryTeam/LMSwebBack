package com.academy.lms.global.cache;

import com.academy.lms.classroom.PublicClassroom;
import com.academy.lms.classroom.ClassroomInfo;
import com.academy.lms.homework.HomeworkDtos.UpcomingHomework;
import com.academy.lms.homework.HomeworkInfo;
import com.academy.lms.homework.HomeworkSummary;
import com.academy.lms.member.MemberDtos.MemberResponse;
import com.academy.lms.submission.SubmissionDtos.SubmissionView;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 마감 직전 새로고침이 몰릴 때 DB까지 가지 않도록 하는 메모리 캐시.
 *
 * 원칙
 * 1) 학생이 새로고침할 때마다 부르는 조회만 캐시한다. 쓰기와 선생님 화면은 그대로 DB를 쓴다.
 * 2) 값이 바뀌는 쓰기가 있으면 커밋 뒤에 해당 키를 지운다. TTL은 놓친 무효화를 위한 안전장치다.
 * 3) Caffeine 의 get(key, loader)는 같은 키를 동시에 하나만 불러온다. 캐시가 비는 순간 500명이
 *    동시에 DB로 몰리는 현상(캐시 스탬피드)이 생기지 않는다.
 *
 * 서버가 한 대라 메모리 캐시로 충분하다. 서버를 늘리면 Redis 로 옮기고, 무효화도 서버 간에 전달해야 한다.
 */
@Component
public class HotCaches {

    /** (반, 학생) 수강 여부. 모든 학생 조회의 권한 검사에 쓰인다 */
    private final Cache<String, Boolean> enrollment = build(Duration.ofMinutes(5), 50_000);
    private final Cache<Long, ClassroomInfo> classroomInfo = build(Duration.ofMinutes(5), 5_000);
    private final Cache<Long, HomeworkInfo> homeworkInfo = build(Duration.ofSeconds(30), 10_000);
    /** 반별 숙제 목록 전체. 공개 시각 필터는 꺼낼 때 현재 시각으로 한다 */
    private final Cache<Long, List<HomeworkSummary>> classroomHomeworks = build(Duration.ofSeconds(30), 5_000);
    /** 학생 대시보드: 마감 전 숙제 + 내 제출 상태 */
    private final Cache<Long, List<UpcomingHomework>> upcoming = build(Duration.ofSeconds(10), 10_000);
    /** (숙제, 학생) 내 제출. 사진 조회 URL(5분)보다 훨씬 짧게 둔다 */
    private final Cache<String, Optional<SubmissionView>> mySubmission = build(Duration.ofSeconds(10), 50_000);
    private final Cache<Long, Long> unreadCount = build(Duration.ofSeconds(10), 10_000);
    private final Cache<Long, MemberResponse> me = build(Duration.ofMinutes(5), 10_000);
    /** 회원가입 화면의 반 목록. 로그인 전이라 요청 제한이 IP 단위로만 걸리므로 캐시가 특히 중요하다 */
    private final Cache<String, List<PublicClassroom>> publicClassrooms = build(Duration.ofSeconds(30), 1);

    private static <K, V> Cache<K, V> build(Duration ttl, long maxSize) {
        return Caffeine.newBuilder().expireAfterWrite(ttl).maximumSize(maxSize).build();
    }

    public static String key(Long a, Long b) {
        return a + ":" + b;
    }

    public Cache<String, Boolean> enrollment() {
        return enrollment;
    }

    public Cache<Long, ClassroomInfo> classroomInfo() {
        return classroomInfo;
    }

    public Cache<Long, HomeworkInfo> homeworkInfo() {
        return homeworkInfo;
    }

    public Cache<Long, List<HomeworkSummary>> classroomHomeworks() {
        return classroomHomeworks;
    }

    public Cache<Long, List<UpcomingHomework>> upcoming() {
        return upcoming;
    }

    public Cache<String, Optional<SubmissionView>> mySubmission() {
        return mySubmission;
    }

    public Cache<Long, Long> unreadCount() {
        return unreadCount;
    }

    public Cache<Long, MemberResponse> me() {
        return me;
    }

    public Cache<String, List<PublicClassroom>> publicClassrooms() {
        return publicClassrooms;
    }

    // ---- 쓰기 이벤트별 무효화 (모두 커밋 뒤에 실행) ----

    public void onHomeworkChanged(Long classroomId, Long homeworkId) {
        AfterCommit.run(() -> {
            classroomHomeworks.invalidate(classroomId);
            if (homeworkId != null) {
                homeworkInfo.invalidate(homeworkId);
            }
            // 어느 학생 대시보드에 걸리는지 찾는 비용보다 전부 지우는 비용이 싸다 (최대 수백 건)
            upcoming.invalidateAll();
        });
    }

    public void onEnrollmentChanged(Long classroomId, Long studentId) {
        AfterCommit.run(() -> {
            enrollment.invalidate(key(classroomId, studentId));
            upcoming.invalidate(studentId);
        });
    }

    public void onSubmissionChanged(Long homeworkId, Long studentId) {
        AfterCommit.run(() -> {
            mySubmission.invalidate(key(homeworkId, studentId));
            upcoming.invalidate(studentId);
        });
    }

    public void onNotificationChanged(Long memberId) {
        AfterCommit.run(() -> unreadCount.invalidate(memberId));
    }

    public void onClassroomListChanged() {
        AfterCommit.run(publicClassrooms::invalidateAll);
    }

    /** 반 이름은 숙제 목록과 학생 대시보드에도 들어 있다 */
    public void onClassroomRenamed(Long classroomId) {
        AfterCommit.run(() -> {
            classroomInfo.invalidate(classroomId);
            classroomHomeworks.invalidate(classroomId);
            homeworkInfo.invalidateAll();
            upcoming.invalidateAll();
            publicClassrooms.invalidateAll();
        });
    }

    /** 학생 이름은 본인 정보와 내 제출 응답에 들어 있다 */
    public void onStudentRenamed(Long studentId) {
        AfterCommit.run(() -> {
            me.invalidate(studentId);
            mySubmission.invalidateAll();
        });
    }

    /** 내 정보에 비밀번호 초기화 여부가 들어 있다 */
    public void onPasswordChanged(Long memberId) {
        AfterCommit.run(() -> me.invalidate(memberId));
    }

    /** 반 삭제는 드물고 영향 범위가 넓으므로 관련 캐시를 모두 비운다 */
    public void onClassroomDeleted(Long classroomId) {
        AfterCommit.run(() -> {
            classroomInfo.invalidate(classroomId);
            classroomHomeworks.invalidate(classroomId);
            homeworkInfo.invalidateAll();
            enrollment.invalidateAll();
            upcoming.invalidateAll();
            mySubmission.invalidateAll();
            publicClassrooms.invalidateAll();
        });
    }

    /** 학생 기록 말소: 드물고 여러 캐시에 흩어져 있으므로 관련 캐시를 모두 비운다 */
    public void onStudentErased(Long studentId) {
        AfterCommit.run(() -> {
            me.invalidate(studentId);
            enrollment.invalidateAll();
            upcoming.invalidateAll();
            mySubmission.invalidateAll();
            unreadCount.invalidateAll();
            classroomHomeworks.invalidateAll();
        });
    }
}
