package com.academy.lms.member;

import com.academy.lms.global.cache.HotCaches;
import com.academy.lms.global.cache.ReadTx;
import com.academy.lms.global.error.BusinessException;
import com.academy.lms.global.error.ErrorCode;
import com.academy.lms.global.security.AuthMember;
import com.academy.lms.global.security.JwtProvider;
import com.academy.lms.member.MemberDtos.ChangePasswordRequest;
import com.academy.lms.member.MemberDtos.LoginRequest;
import com.academy.lms.member.MemberDtos.LoginResult;
import com.academy.lms.member.MemberDtos.MemberResponse;
import com.academy.lms.signup.SignupService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final SignupService signupService;
    private final HotCaches caches;
    private final ReadTx readTx;
    /** 없는 아이디로 로그인할 때도 BCrypt 비교를 한 번 해서, 응답 시간으로 아이디 존재 여부를 알 수 없게 한다 */
    private final String dummyHash;

    public AuthService(MemberRepository memberRepository, PasswordEncoder passwordEncoder, JwtProvider jwtProvider,
                       SignupService signupService, HotCaches caches, ReadTx readTx) {
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtProvider = jwtProvider;
        this.signupService = signupService;
        this.caches = caches;
        this.readTx = readTx;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    /**
     * BCrypt 비교(약 수십~100ms)는 CPU 작업이므로 트랜잭션 밖에서 한다.
     * 트랜잭션 안에서 하면 그동안 DB 커넥션을 붙잡아, 로그인이 몰릴 때 커넥션 풀(10개)이 바닥난다.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public LoginResult login(LoginRequest request) {
        Member member = memberRepository.findByLoginId(request.loginId())
                .filter(Member::isActive)
                .orElse(null);
        if (member == null) {
            // 회원이 없으면 승인 대기 중인 가입 요청인지 확인한다 (비밀번호까지 맞을 때만 알려 준다)
            boolean pending = signupService.pendingPasswordHash(request.loginId())
                    .filter(hash -> passwordEncoder.matches(request.password(), hash))
                    .isPresent();
            if (pending) {
                throw new BusinessException(ErrorCode.SIGNUP_PENDING);
            }
            passwordEncoder.matches(request.password(), dummyHash);
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        if (!passwordEncoder.matches(request.password(), member.getPasswordHash())) {
            throw new BusinessException(ErrorCode.LOGIN_FAILED);
        }
        String token = jwtProvider.issue(member.getId(), member.getRole());
        return new LoginResult(token, MemberResponse.from(member));
    }

    /** 대시보드가 새로고침마다 부르므로 캐시한다. 트랜잭션을 걸지 않아야 캐시 적중 시 DB 커넥션을 쓰지 않는다 */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MemberResponse me(AuthMember me) {
        MemberResponse response = caches.me().get(me.id(), id -> readTx.run(() -> memberRepository.findById(id)
                .filter(Member::isActive)
                .map(MemberResponse::from)
                .orElse(null)));
        if (response == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return response;
    }

    @Transactional
    public void changePassword(AuthMember me, ChangePasswordRequest request) {
        Member member = memberRepository.findById(me.id())
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (!passwordEncoder.matches(request.currentPassword(), member.getPasswordHash())) {
            throw new BusinessException(ErrorCode.INVALID_PASSWORD);
        }
        // 같은 비밀번호로 "바꾸면" 초기 비밀번호를 그대로 쓰면서 안내만 사라진다
        if (request.newPassword().equals(request.currentPassword())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "지금 비밀번호와 다른 비밀번호를 적어 주세요.");
        }
        member.changePassword(passwordEncoder.encode(request.newPassword()));
        caches.onPasswordChanged(me.id());
    }
}
