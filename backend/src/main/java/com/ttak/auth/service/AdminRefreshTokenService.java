package com.ttak.auth.service;

import com.ttak.auth.domain.AdminRefreshToken;
import com.ttak.auth.mapper.AdminRefreshTokenMapper;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 관리자 Refresh Token 발급, 교체(재발급), 재사용 탐지, 무효화 (FR-AUTH-04, NFR-SEC-02, F-0 결정 C).
 *
 * 규칙은 회원(RefreshTokenService)과 같고, **만료만 다르다**:
 * 로그인부터 8시간(ttak.admin-refresh-token.ttl). 재발급한 새 토큰은 이전 토큰의 만료 시각을 그대로 물려받는다.
 * 관리자 권한은 판매자 승인·수수료율 변경까지 할 수 있어서, 도난당해도 쓸 수 있는 시간이 계속 늘어나지 않게 한다.
 *
 * 토큰 원문 만들기(generateRawToken)와 해시(hash)는 회원 것을 그대로 쓴다 (같은 패키지).
 * 원문은 로그에 남기지 않는다 (conventions.md 10장).
 */
@Service
@RequiredArgsConstructor
public class AdminRefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(AdminRefreshTokenService.class);

    private final AdminRefreshTokenMapper mapper;
    private final AdminRefreshTokenProperties properties;
    /** 재사용 유예(10초)는 회원과 같은 값 */
    private final RefreshTokenProperties memberProperties;
    private final Clock clock;

    /** 로그인할 때: 새 로그인 묶음, 만료는 지금 + 8시간 */
    @Transactional
    public AdminRefreshTokenGrant issue(long adminId) {
        LocalDateTime now = now();
        return issueInFamily(adminId, UUID.randomUUID().toString(), now, now.plus(properties.ttl()));
    }

    /**
     * 재발급. 판단 순서는 회원과 같다 (api.md 4.2 재사용 탐지 표):
     *   1. 없는 토큰                  → 401
     *   2. 무효화됐거나 만료됨         → 401
     *   3. 이미 교체됨 + 10초 이내     → 401만 (여러 탭이 동시에 재발급)
     *   4. 이미 교체됨 + 10초 넘음     → 같은 묶음 전부 무효화 + WARN + 401 (도난)
     *   5. 정상                       → 교체 + 새 토큰 (만료 시각은 물려받음)
     *
     * noRollbackFor: 4번의 "묶음 무효화"가 401 예외와 함께 롤백되지 않게 (회원 것의 주석 참고)
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public AdminRefreshTokenGrant rotate(String rawToken) {
        LocalDateTime now = now();

        AdminRefreshToken token = mapper.findByTokenHash(RefreshTokenService.hash(rawToken))
                .orElseThrow(() -> invalid(null));

        if (token.isRevoked() || token.isExpired(now)) {
            throw invalid(token);
        }

        if (token.isReplaced()) {
            if (token.isReplacedWithin(now, memberProperties.reuseGrace())) {
                throw invalid(token);
            }
            mapper.revokeFamily(token.getFamilyId(), now);
            // 관리자 토큰 도난 의심. 관리자 ID와 묶음 ID만 남기고 토큰 값은 남기지 않는다
            log.warn("관리자 Refresh Token 재사용 탐지, 로그인 묶음 무효화: adminId={}, familyId={}",
                    token.getAdminId(), token.getFamilyId());
            throw invalid(token);
        }

        // 조건부 UPDATE: 같은 토큰으로 동시에 온 다른 요청이 먼저 교체했으면 0 → 3번과 같은 상황
        if (mapper.markReplaced(token.getAdminRefreshTokenId(), now) == 0) {
            throw invalid(token);
        }

        // ★ 만료 시각을 물려받는다. now + ttl로 바꾸면 쓸 때마다 8시간씩 늘어난다 (AdminRefreshTokenServiceTest가 막음)
        return issueInFamily(token.getAdminId(), token.getFamilyId(), now, token.getExpiresAt());
    }

    /** 로그아웃: 받은 토큰의 로그인 묶음을 모두 무효화. 없거나 이미 무효여도 오류를 내지 않는다 */
    @Transactional
    public void logout(String rawToken) {
        mapper.findByTokenHash(RefreshTokenService.hash(rawToken))
                .ifPresent(token -> mapper.revokeFamily(token.getFamilyId(), now()));
    }

    private AdminRefreshTokenGrant issueInFamily(long adminId, String familyId, LocalDateTime now, LocalDateTime expiresAt) {
        String rawToken = RefreshTokenService.generateRawToken();
        AdminRefreshToken token = AdminRefreshToken.issue(adminId, RefreshTokenService.hash(rawToken), familyId, now, expiresAt);
        mapper.insert(token);
        return new AdminRefreshTokenGrant(adminId, rawToken, token.remaining(now));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    /** detail에는 ID만 (conventions.md 8장). 응답 코드는 회원과 같은 REFRESH_TOKEN_INVALID */
    private static BusinessException invalid(AdminRefreshToken token) {
        return token == null
                ? new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID)
                : new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID, "adminRefreshTokenId=" + token.getAdminRefreshTokenId());
    }
}