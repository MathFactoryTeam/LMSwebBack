package com.academy.lms.member;

import com.academy.lms.global.security.AuthMember;
import com.academy.lms.member.MemberDtos.CreateStudentRequest;
import com.academy.lms.member.MemberDtos.CreateTeacherRequest;
import com.academy.lms.member.MemberDtos.MemberResponse;
import com.academy.lms.member.MemberDtos.PasswordResetResult;
import com.academy.lms.member.MemberDtos.RenameStudentRequest;
import com.academy.lms.member.MemberDtos.TeacherRow;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 역할 검사는 SecurityConfig 에서 한다 (학생 생성, 이름 변경, 비밀번호 초기화: 선생님, 관리자 / 선생님 생성, 목록: 관리자) */
@RestController
@RequestMapping("/api/members")
public class MemberController {

    private final MemberService memberService;

    public MemberController(MemberService memberService) {
        this.memberService = memberService;
    }

    @PostMapping("/students")
    @ResponseStatus(HttpStatus.CREATED)
    public MemberResponse createStudent(@Valid @RequestBody CreateStudentRequest request) {
        return memberService.createStudent(request);
    }

    /** 학생 이름 바꾸기. 선생님은 내 반 학생만, 관리자는 모든 학생 */
    @PatchMapping("/students/{studentId}")
    public MemberResponse renameStudent(@AuthenticationPrincipal AuthMember me, @PathVariable Long studentId,
                                        @Valid @RequestBody RenameStudentRequest request) {
        return memberService.renameStudent(studentId, request, me);
    }

    /** 학생 비밀번호 초기화. 선생님은 내 반 학생만, 관리자는 모든 학생 */
    @PostMapping("/students/{studentId}/password-reset")
    public PasswordResetResult resetStudentPassword(@AuthenticationPrincipal AuthMember me,
                                                    @PathVariable Long studentId) {
        return memberService.resetStudentPassword(studentId, me);
    }

    @GetMapping("/teachers")
    public List<TeacherRow> teachers() {
        return memberService.teachers();
    }

    @PostMapping("/teachers")
    @ResponseStatus(HttpStatus.CREATED)
    public MemberResponse createTeacher(@Valid @RequestBody CreateTeacherRequest request) {
        return memberService.createTeacher(request);
    }
}
