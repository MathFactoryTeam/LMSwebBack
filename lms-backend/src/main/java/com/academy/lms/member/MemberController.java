package com.academy.lms.member;

import com.academy.lms.member.MemberDtos.CreateStudentRequest;
import com.academy.lms.member.MemberDtos.CreateTeacherRequest;
import com.academy.lms.member.MemberDtos.MemberResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 역할 검사는 SecurityConfig 에서 한다 (학생 생성: 선생님, 관리자 / 선생님 생성: 관리자) */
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

    @PostMapping("/teachers")
    @ResponseStatus(HttpStatus.CREATED)
    public MemberResponse createTeacher(@Valid @RequestBody CreateTeacherRequest request) {
        return memberService.createTeacher(request);
    }
}
