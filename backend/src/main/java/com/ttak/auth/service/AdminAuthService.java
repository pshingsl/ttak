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
 * 관리자 로그인·재발급·로그아웃 (FR-AUTH-04, api.md 3.1, 4.2-2).
 * 로그인은 회원과 같은 규칙(잠금, 같은 응답, 같은 시간)을 따른다. 비밀번호 비교는 PasswordVerifier를 같이 쓴다.
 *
 * 로그인하면 Refresh Token(쿠키)도 준다 (F-0 결정 C, 2027-01-01). 로그인부터 8시간 동안만 재발급할 수 있다.
 * @Transactional이 없는 이유는 AuthService와 같다 (BCrypt 비교 동안 DB 연결을 붙잡지 않음).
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
    private final AdminRefreshTokenService adminRefreshTokenService;

    public AdminIssuedTokens login(LoginRequest request, String clientIp) {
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
        return issueTokens(admin, adminRefreshTokenService.issue(admin.getAdminId()));
    }

    /**
     * Access Token 재발급 (api.md 4.2-2). Refresh Token도 새로 바뀌지만, 끝나는 시각은 로그인 때 그대로다.
     * 쿠키가 없으면 컨트롤러가 null을 넘긴다 → 401 REFRESH_TOKEN_INVALID
     */
    public AdminIssuedTokens refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }

        AdminRefreshTokenGrant grant = adminRefreshTokenService.rotate(rawRefreshToken);

        // 외래 키 때문에 없을 수 없다. 생겼다면 데이터 오류라 다시 로그인시킨다
        Admin admin = adminMapper.findById(grant.adminId())
                .orElseThrow(() -> new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID, "adminId=" + grant.adminId()));

        return issueTokens(admin, grant);
    }

    /** 로그아웃 (api.md 3.1). 쿠키가 없어도 오류를 내지 않는다 (회원과 같음) */
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            adminRefreshTokenService.logout(rawRefreshToken);
        }
    }

    /** 로그인·재발급 공통: ADMIN 종류의 Access Token + 응답 본문 + 쿠키로 보낼 값 */
    private AdminIssuedTokens issueTokens(Admin admin, AdminRefreshTokenGrant grant) {
        String accessToken = jwtProvider.createAccessToken(new AuthUser(admin.getAdminId(), UserType.ADMIN));
        AdminTokenResponse body = new AdminTokenResponse(
                accessToken,
                jwtProvider.accessTokenTtl().toSeconds(),
                new AdminTokenResponse.AdminSummary(admin.getAdminId(), admin.getName()));
        return new AdminIssuedTokens(body, grant.refreshToken(), grant.maxAge());
    }
}