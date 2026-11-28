package com.academy.lms.homework;

import com.academy.lms.global.security.AuthMember;
import com.academy.lms.homework.HomeworkDtos.HomeworkDetail;
import com.academy.lms.homework.HomeworkDtos.HomeworkRequest;
import com.academy.lms.homework.HomeworkDtos.UpcomingHomework;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HomeworkController {

    private final HomeworkService homeworkService;

    public HomeworkController(HomeworkService homeworkService) {
        this.homeworkService = homeworkService;
    }

    @PostMapping("/api/classrooms/{classroomId}/homeworks")
    @ResponseStatus(HttpStatus.CREATED)
    public HomeworkDetail create(@AuthenticationPrincipal AuthMember me, @PathVariable Long classroomId,
                                 @Valid @RequestBody HomeworkRequest request) {
        return homeworkService.create(classroomId, request, me);
    }

    @GetMapping("/api/classrooms/{classroomId}/homeworks")
    public List<HomeworkSummary> list(@AuthenticationPrincipal AuthMember me, @PathVariable Long classroomId) {
        return homeworkService.list(classroomId, me);
    }

    @GetMapping("/api/homeworks/upcoming")
    public List<UpcomingHomework> upcoming(@AuthenticationPrincipal AuthMember me) {
        return homeworkService.upcoming(me);
    }

    @GetMapping("/api/homeworks/{homeworkId}")
    public HomeworkDetail get(@AuthenticationPrincipal AuthMember me, @PathVariable Long homeworkId) {
        return homeworkService.get(homeworkId, me);
    }

    @PutMapping("/api/homeworks/{homeworkId}")
    public HomeworkDetail update(@AuthenticationPrincipal AuthMember me, @PathVariable Long homeworkId,
                                 @Valid @RequestBody HomeworkRequest request) {
        return homeworkService.update(homeworkId, request, me);
    }
}
