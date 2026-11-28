package com.academy.lms.dashboard;

import com.academy.lms.classroom.ClassroomDtos.ClassroomResponse;
import com.academy.lms.classroom.ClassroomService;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.homework.HomeworkDtos.UpcomingHomework;
import com.academy.lms.homework.HomeworkService;
import com.academy.lms.member.AuthService;
import com.academy.lms.member.MemberDtos.MemberResponse;
import com.academy.lms.notification.NotificationService;
import com.academy.lms.signup.SignupService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 메인 화면 한 번에 필요한 데이터를 API 한 번으로 준다.
 * 화면이 API 3~4개를 따로 부르면 새로고침 1번이 요청 3~4개가 되므로, 이 엔드포인트로 묶는다.
 * 학생 응답은 전부 캐시에서 나오므로, 캐시에 있으면 DB를 전혀 쓰지 않는다.
 */
@RestController
public class DashboardController {

    private final AuthService authService;
    private final HomeworkService homeworkService;
    private final NotificationService notificationService;
    private final ClassroomService classroomService;
    private final SignupService signupService;

    public DashboardController(AuthService authService, HomeworkService homeworkService,
                               NotificationService notificationService, ClassroomService classroomService,
                               SignupService signupService) {
        this.authService = authService;
        this.homeworkService = homeworkService;
        this.notificationService = notificationService;
        this.classroomService = classroomService;
        this.signupService = signupService;
    }

    @GetMapping("/api/dashboard")
    public Dashboard dashboard(@AuthenticationPrincipal AuthMember me) {
        MemberResponse profile = authService.me(me);
        long unread = notificationService.unreadCount(me);
        if (me.isStudent()) {
            return new Dashboard(profile, unread, homeworkService.upcoming(me), null, null);
        }
        return new Dashboard(profile, unread, null, classroomService.list(me), signupService.pendingCount(me));
    }

    /** 학생: upcomingHomeworks 채움 / 선생님: classrooms, pendingSignupCount 채움 */
    public record Dashboard(
            MemberResponse me,
            long unreadNotificationCount,
            List<UpcomingHomework> upcomingHomeworks,
            List<ClassroomResponse> classrooms,
            Long pendingSignupCount) {
    }
}
