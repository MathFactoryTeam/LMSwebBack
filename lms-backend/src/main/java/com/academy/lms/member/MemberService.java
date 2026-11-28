package com.academy.lms.member;

import com.academy.lms.global.common.PhoneNumbers;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.member.MemberDtos.CreateStudentRequest;
import com.academy.lms.member.MemberDtos.CreateTeacherRequest;
import com.academy.lms.member.MemberDtos.MemberResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class MemberService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    public MemberService(MemberRepository memberRepository, PasswordEncoder passwordEncoder) {
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /** 학생 계정은 선생님이나 관리자가 만들고 초기 비밀번호를 알려 준다 */
    public MemberResponse createStudent(CreateStudentRequest request) {
        ensureLoginIdAvailable(request.loginId());
        String phone = request.phone() == null || request.phone().isBlank() ? null : PhoneNumbers.mobile(request.phone());
        Member student = Member.student(request.loginId(), passwordEncoder.encode(request.initialPassword()),
                request.name(), phone, request.guardianConsentAt());
        return MemberResponse.from(memberRepository.save(student));
    }

    public MemberResponse createTeacher(CreateTeacherRequest request) {
        ensureLoginIdAvailable(request.loginId());
        Member teacher = Member.teacher(request.loginId(), passwordEncoder.encode(request.initialPassword()),
                request.name(), request.email());
        return MemberResponse.from(memberRepository.save(teacher));
    }

    private void ensureLoginIdAvailable(String loginId) {
        if (memberRepository.existsByLoginId(loginId)) {
            throw new BusinessException(ErrorCode.DUPLICATE_LOGIN_ID);
        }
    }
}
