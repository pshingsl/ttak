package com.ttak.admin.service;

import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 서버가 켜질 때 첫 관리자 계정을 만든다 (FR-AUTH-04, conventions.md 16장).
 *
 * [ApplicationRunner]
 * Spring이 앱을 다 띄운 직후(요청을 받기 시작하기 직전) 한 번 실행해 주는 인터페이스.
 * 여기서 예외가 나면 서버가 켜지지 않는다.
 *
 * [이미 있으면 아무것도 바꾸지 않는 이유]
 * 켤 때마다 .env 값으로 덮어쓰면, 나중에 비밀번호를 바꿔도 재시작할 때 .env 값으로 몰래 되돌아간다.
 * 비밀번호를 바꾸는 방법은 이 클래스가 아니라 따로 정한다 (6-5c 약점과 대안 참고).
 *
 * [회원가입과 달리 비밀번호 규칙(영문·숫자·특수문자)을 검사하지 않는 이유]
 * 관리자 비밀번호는 사람이 화면에서 입력하는 게 아니라 운영자가 .env에 넣는다.
 * 무작위로 길게 만든 값이면 충분히 강하다. 길이(12자 이상)만 본다 (AdminBootstrapProperties).
 */
@Component
@RequiredArgsConstructor
public class AdminAccountInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountInitializer.class);

    private final AdminBootstrapProperties properties;
    private final AdminMapper adminMapper;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.isConfigured()) {
            log.info("관리자 계정 설정(ADMIN_LOGIN_ID)이 없어 만들지 않습니다");
            return;
        }

        if (adminMapper.findByLoginId(properties.loginId()).isPresent()) {
            // 아이디는 공개하지 않는 값이라 로그에 남기지 않는다
            log.info("관리자 계정이 이미 있어 그대로 둡니다");
            return;
        }

        Admin admin = Admin.create(
                properties.loginId(),
                passwordEncoder.encode(properties.password()),
                properties.name(),
                LocalDateTime.now(clock));
        adminMapper.insert(admin);

        log.info("관리자 계정을 만들었습니다 (adminId={})", admin.getAdminId());
    }
}