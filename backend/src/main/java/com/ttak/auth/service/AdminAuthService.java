package com.ttak.auth.service;

import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.auth.dto.AdminTokenResponse;
import com.ttak.auth.dto.LoginRequest;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.PasswordVerifier;
import com.ttak.common.security.UserType;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 관리자 로그인 (FR-AUTH-04, api.md 3.1).
 * 회원 로그인과 같은 규칙(잠금, 같은 응답, 같은 시간)을 따른다. 비밀번호 비교는 PasswordVerifier를 같이 쓴다.
 */
@Service
@RequiredArgsConstructor
public class AdminAuthService {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);

    /**
     * 로그인 시도 제한의 키 앞에 붙인다. 회원 아이디와 관리자 아이디는 다른 테이블이라 같은 문자열일 수 있다.
     * 앞에 붙이지 않으면, 회원 "admin01"을 5번 틀리면 관리자 "admin01"까지 같이 잠긴다.
     */
    private static final String LIMIT_KEY_PREFIX = "admin:";

    private final AdminMapper adminMapper;
    private final PasswordVerifier passwordVerifier;
    private final JwtProvider jwtProvider;
    private final LoginAttemptLimiter loginAttemptLimiter;

    public AdminTokenResponse login(LoginRequest request, String clientIp) {
        String limitKey = LIMIT_KEY_PREFIX + request.loginId();
        loginAttemptLimiter.checkNotLocked(limitKey, clientIp);

        Optional<Admin> found = adminMapper.findByLoginId(request.loginId());
        String storedHash = found.map(Admin::getPasswordHash).orElse(null);

        if (!passwordVerifier.matches(request.password(), storedHash)) {
            loginAttemptLimiter.recordFailure(limitKey, clientIp);
            // 관리자 로그인 실패는 드물고, 관리자 계정이 뚫리면 피해가 커서 하나하나 WARN으로 남긴다.
            // 배포 서버에서 갑자기 늘면 누가 관리자 화면을 노리고 있다는 신호다. 아이디는 남기지 않는다.
            log.warn("관리자 로그인 실패: ip={}", clientIp);
            throw new BusinessException(ErrorCode.INVALID_CREDENTIALS);
        }

        loginAttemptLimiter.recordSuccess(limitKey, clientIp);

        Admin admin = found.orElseThrow();
        String accessToken = jwtProvider.createAccessToken(new AuthUser(admin.getAdminId(), UserType.ADMIN));
        return new AdminTokenResponse(
                accessToken,
                jwtProvider.accessTokenTtl().toSeconds(),
                new AdminTokenResponse.AdminSummary(admin.getAdminId(), admin.getName()));
    }
}