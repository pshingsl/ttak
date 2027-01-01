package com.ttak.auth.domain;

import lombok.Getter;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 관리자의 Refresh Token 한 개 (ERD admin_refresh_token, F-0 결정 C).
 *
 * 회원 토큰(RefreshToken)과 상태 판단은 같다. 다른 점은 만료 시각 하나다.
 *   회원:   재발급할 때마다 "그때부터 14일" (쓰면 늘어남)
 *   관리자: 로그인한 때부터 8시간. 재발급한 새 토큰도 **이전 토큰의 만료 시각을 그대로 물려받는다** (늘어나지 않음)
 * 그래서 issue()가 유효 기간(ttl)이 아니라 만료 시각(expiresAt)을 받는다. 계산은 서비스가 한다 (로그인: now + ttl, 재발급: 물려받음).
 *
 * 상태 (시각 칸으로 판단, 회원과 같음):
 *   정상:   replacedAt == null && revokedAt == null && 만료 전
 *   교체됨: replacedAt != null
 *   무효:   revokedAt != null
 *
 * 토큰 원문은 이 객체에 없다. SHA-256 해시만 있다.
 * 도메인은 Clock을 모른다. "지금"은 서비스가 넘긴다.
 */
@Getter
public class AdminRefreshToken {

    private Long adminRefreshTokenId;
    private Long adminId;
    private String tokenHash;
    private String familyId;
    private LocalDateTime expiresAt;
    private LocalDateTime replacedAt;
    private LocalDateTime revokedAt;
    private LocalDateTime createdAt;

    /** MyBatis 전용. 우리 코드는 issue()로만 만든다 */
    private AdminRefreshToken() {
    }

    /**
     * 새 토큰을 만든다.
     *
     * @param familyId  로그인이면 새 UUID, 재발급이면 이전 토큰의 값
     * @param expiresAt 로그인이면 now + 8시간, 재발급이면 이전 토큰의 만료 시각
     * @throws IllegalArgumentException 만료 시각이 지금보다 뒤가 아니면 (이미 끝난 토큰을 만들지 않음)
     */
    public static AdminRefreshToken issue(long adminId, String tokenHash, String familyId,
                                          LocalDateTime now, LocalDateTime expiresAt) {
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(expiresAt, "expiresAt");
        if (!expiresAt.isAfter(now)) {
            throw new IllegalArgumentException("만료 시각은 지금보다 뒤여야 합니다");
        }
        AdminRefreshToken token = new AdminRefreshToken();
        token.adminId = adminId;
        token.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
        token.familyId = Objects.requireNonNull(familyId, "familyId");
        token.createdAt = now;
        token.expiresAt = expiresAt;
        return token;
    }

    /** 만료 시각 "그 순간"부터 만료 (지금 ≥ 만료 시각). 회원 토큰과 같은 기준 */
    public boolean isExpired(LocalDateTime now) {
        return !now.isBefore(expiresAt);
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isReplaced() {
        return replacedAt != null;
    }

    /** 교체된 지 grace(10초) 이내인지. 정확히 10초는 이내로 본다 (회원과 같음, S-06) */
    public boolean isReplacedWithin(LocalDateTime now, Duration grace) {
        return isReplaced() && !now.isAfter(replacedAt.plus(grace));
    }

    /**
     * 만료까지 남은 시간. 쿠키의 Max-Age로 쓴다 (브라우저가 DB 만료와 같은 때 쿠키를 지우게).
     * 재발급할수록 줄어든다. 이미 만료됐으면 0
     */
    public Duration remaining(LocalDateTime now) {
        Duration left = Duration.between(now, expiresAt);
        return left.isNegative() ? Duration.ZERO : left;
    }
}