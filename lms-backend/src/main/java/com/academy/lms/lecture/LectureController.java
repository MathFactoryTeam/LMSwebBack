package com.academy.lms.lecture;

import com.academy.lms.global.security.AuthMember;
import com.academy.lms.lecture.LectureDtos.LectureRequest;
import com.academy.lms.lecture.LectureDtos.LectureView;
import com.academy.lms.lecture.LectureDtos.WatchRequest;
import com.academy.lms.lecture.LectureDtos.WatchRow;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LectureController {

    private final LectureService lectureService;
    private final LectureWatchService watchService;

    public LectureController(LectureService lectureService, LectureWatchService watchService) {
        this.lectureService = lectureService;
        this.watchService = watchService;
    }

    @PostMapping("/api/classrooms/{classroomId}/lectures")
    @ResponseStatus(HttpStatus.CREATED)
    public LectureView create(@AuthenticationPrincipal AuthMember me, @PathVariable Long classroomId,
                              @Valid @RequestBody LectureRequest request) {
        return lectureService.create(classroomId, request, me);
    }

    @GetMapping("/api/classrooms/{classroomId}/lectures")
    public List<LectureView> list(@AuthenticationPrincipal AuthMember me, @PathVariable Long classroomId) {
        return lectureService.list(classroomId, me);
    }

    @GetMapping("/api/lectures/{lectureId}")
    public LectureView get(@AuthenticationPrincipal AuthMember me, @PathVariable Long lectureId) {
        return lectureService.get(lectureId, me);
    }

    @PutMapping("/api/lectures/{lectureId}")
    public LectureView update(@AuthenticationPrincipal AuthMember me, @PathVariable Long lectureId,
                              @Valid @RequestBody LectureRequest request) {
        return lectureService.update(lectureId, request, me);
    }

    @DeleteMapping("/api/lectures/{lectureId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthMember me, @PathVariable Long lectureId) {
        lectureService.delete(lectureId, me);
    }

    /** 학생 화면이 보낸다: 재생 시작, 재생 중 화면 이탈, 머문 시간 */
    @PostMapping("/api/lectures/{lectureId}/watch")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void watch(@AuthenticationPrincipal AuthMember me, @PathVariable Long lectureId,
                      @Valid @RequestBody WatchRequest request) {
        watchService.record(lectureId, request, me);
    }

    /** 담당 선생님만: 학생별 재생 여부, 이탈 횟수, 머문 시간 */
    @GetMapping("/api/lectures/{lectureId}/watches")
    public List<WatchRow> watches(@AuthenticationPrincipal AuthMember me, @PathVariable Long lectureId) {
        return watchService.list(lectureId, me);
    }
}
