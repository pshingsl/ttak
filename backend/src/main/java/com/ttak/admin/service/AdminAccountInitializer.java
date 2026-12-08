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
import java.util.Optional;

/**
 * 서버가 켜질 때 첫 관리자 계정을 만든다 (FR-AUTH-04, conventions.md 16장).
 *
 * [ApplicationRunner]
 * Spring이 앱을 다 띄운 직후(요청을 받기 시작하기 직전) 한 번 실행해 주는 인터페이스.
 * 여기서 예외가 나면 서버가 켜지지 않는다.
 *
 * [이미 있으면 .env 비밀번호와 맞춘다] (7-4에서 바꿈, 7-1 약점 1)
 * 관리자 작업 기록(admin_audit_log)과 seller.reviewed_by가 admin_id를 외래 키로 가리켜서,
 * "관리자 행을 지우고 재시작"하는 비밀번호 변경 방법을 더는 쓸 수 없다.
 * P1에는 관리자 비밀번호 변경 화면이 없어서 .env가 유일한 기준이다. 그래서 켤 때 비교해서 다르면 .env 값으로 바꾼다.
 * 몰래 바뀌지 않게 바꿀 때는 WARN을 남긴다. 비교는 BCrypt 한 번(약 0.1초)이라 시작 시간에 거의 영향이 없다.
 * 관리자 화면에서 비밀번호를 바꾸는 기능이 생기면(P2 이후) 이 규칙을 다시 정해야 한다. 그대로 두면 재시작 때 되돌아간다.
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

        Optional<Admin> existing = adminMapper.findByLoginId(properties.loginId());
        if (existing.isPresent()) {
            Admin admin = existing.get();
            if (passwordEncoder.matches(properties.password(), admin.getPasswordHash())) {
                log.info("관리자 계정이 이미 있고 비밀번호도 같아 그대로 둡니다 (adminId={})", admin.getAdminId());
            } else {
                adminMapper.updatePasswordHash(admin.getAdminId(), passwordEncoder.encode(properties.password()));
                // 아이디·비밀번호는 남기지 않는다. 누가 .env를 바꿨는지 운영자가 알아챌 수 있게 WARN으로
                log.warn("관리자 비밀번호를 .env(ADMIN_PASSWORD) 값으로 바꿨습니다 (adminId={})", admin.getAdminId());
            }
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