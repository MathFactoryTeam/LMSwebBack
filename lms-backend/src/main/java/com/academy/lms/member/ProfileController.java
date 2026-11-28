package com.academy.lms.member;

import com.academy.lms.global.common.PhoneNumbers;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.member.MemberDtos.ProfileView;
import com.academy.lms.member.MemberDtos.UpdateProfileRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 정보 보기와 수정. 비밀번호 변경은 PATCH /api/auth/password 를 쓴다.
 * 응답에는 선생님 메모(student_note)가 절대 들어가지 않는다.
 */
@RestController
@RequestMapping("/api/me/profile")
public class ProfileController {

    private final MemberRepository memberRepository;

    public ProfileController(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ProfileView get(@AuthenticationPrincipal AuthMember me) {
        return ProfileView.from(load(me));
    }

    @PatchMapping
    @Transactional
    public ProfileView update(@AuthenticationPrincipal AuthMember me, @Valid @RequestBody UpdateProfileRequest request) {
        Member member = load(me);
        member.changePhone(PhoneNumbers.mobile(request.phone()));
        return ProfileView.from(member);
    }

    private Member load(AuthMember me) {
        return memberRepository.findById(me.id())
                .filter(Member::isActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }
}
