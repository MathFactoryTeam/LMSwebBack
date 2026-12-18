package com.academy.lms.admin;

import com.academy.lms.admin.AdminDtos.AdminStudentPage;
import com.academy.lms.admin.AdminDtos.ErasureResult;
import com.academy.lms.global.security.AuthMember;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 전용 학생 관리. 역할 검사는 SecurityConfig 에서 한다 (/api/admin/** 는 관리자만).
 * 선생님은 학생을 반에서 내보낼 수만 있고, 기록 말소는 관리자만 할 수 있다.
 */
@RestController
@RequestMapping("/api/admin/students")
public class AdminStudentController {

    private final StudentErasureService erasureService;

    public AdminStudentController(StudentErasureService erasureService) {
        this.erasureService = erasureService;
    }

    /** 학생 찾기. query: 이름이나 아이디 일부 */
    @GetMapping
    public AdminStudentPage list(@RequestParam(required = false) String query) {
        return erasureService.search(query);
    }

    /**
     * 학생 기록 말소: 계정, 제출, 사진, 질문, 알림, 메모, 가입 요청을 모두 지운다. 되돌릴 수 없다.
     * 실수를 막기 위해 confirm 에 그 학생의 아이디를 그대로 적어야 한다.
     */
    @DeleteMapping("/{studentId}")
    public ErasureResult erase(@AuthenticationPrincipal AuthMember me, @PathVariable Long studentId,
                               @RequestParam(required = false) String confirm) {
        return erasureService.erase(studentId, confirm, me);
    }
}
