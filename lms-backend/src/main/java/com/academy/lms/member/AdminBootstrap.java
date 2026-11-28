package com.academy.lms.member;

import com.academy.lms.global.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** 관리자가 한 명도 없을 때만, 환경 변수로 받은 첫 관리자 계정을 만든다. */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AppProperties.Bootstrap properties;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrap(AppProperties.Bootstrap properties, MemberRepository memberRepository,
                          PasswordEncoder passwordEncoder) {
        this.properties = properties;
        this.memberRepository = memberRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!StringUtils.hasText(properties.adminLoginId()) || !StringUtils.hasText(properties.adminPassword())) {
            return;
        }
        if (memberRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        String name = StringUtils.hasText(properties.adminName()) ? properties.adminName() : "관리자";
        memberRepository.save(Member.admin(properties.adminLoginId(),
                passwordEncoder.encode(properties.adminPassword()), name));
        log.info("첫 관리자 계정을 만들었습니다: {}", properties.adminLoginId());
    }
}
