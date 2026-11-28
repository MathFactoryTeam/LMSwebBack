package com.academy.lms.classroom;

import com.academy.lms.classroom.ClassroomDtos.ClassroomResponse;
import com.academy.lms.classroom.ClassroomDtos.CreateClassroomRequest;
import com.academy.lms.classroom.ClassroomDtos.EnrollRequest;
import com.academy.lms.classroom.ClassroomDtos.EnrollResult;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.classroom.ClassroomDtos.StudentRow;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/classrooms")
public class ClassroomController {

    private final ClassroomService classroomService;

    public ClassroomController(ClassroomService classroomService) {
        this.classroomService = classroomService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClassroomResponse create(@AuthenticationPrincipal AuthMember me,
                                    @Valid @RequestBody CreateClassroomRequest request) {
        return classroomService.create(request, me);
    }

    @GetMapping
    public List<ClassroomResponse> list(@AuthenticationPrincipal AuthMember me) {
        return classroomService.list(me);
    }

    @DeleteMapping("/{classroomId}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal AuthMember me, @PathVariable Long classroomId) {
        classroomService.delete(classroomId, me);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{classroomId}/students")
    public EnrollResult enroll(@AuthenticationPrincipal AuthMember me, @PathVariable Long classroomId,
                               @Valid @RequestBody EnrollRequest request) {
        return classroomService.enroll(classroomId, request, me);
    }

    @GetMapping("/{classroomId}/students")
    public List<StudentRow> students(@AuthenticationPrincipal AuthMember me, @PathVariable Long classroomId) {
        return classroomService.students(classroomId, me);
    }
}
