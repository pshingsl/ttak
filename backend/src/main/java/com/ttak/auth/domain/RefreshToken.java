package com.ttak.auth.domain;

import lombok.Getter;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 회원의 Refresh Token 한 개 (ERD refresh_token).
 *
 * 토큰 원문은 이 객체에 없다. 원문은 발급할 때 한 번 쿠키로 보내고 버린다. DB와 이 객체에는 SHA-256 해시만 있다.
 *
 * 상태는 세 가지다. 따로 status 컬럼을 두지 않고 시각 컬럼으로 판단한다 (ERD 설계).
 *   정상:   replacedAt == null && revokedAt == null && 만료 전
 *   교체됨: replacedAt != null  (재발급으로 새 토큰에 자리를 넘김)
 *   무효:   revokedAt != null   (로그아웃, 또는 재사용 탐지로 묶음 전체 무효화)
 *
 * 판단하는 메서드가 모두 "지금(now)"을 파라미터로 받는다. 도메인은 Clock을 모르고(Spring 빈이라서),
 * 서비스가 LocalDateTime.now(clock)으로 구해서 넘긴다. 그래서 테스트에서 시각을 마음대로 넣을 수 있다.
 */
@Getter
public class RefreshToken {

    private Long refreshTokenId;
    private Long memberId;
    private String tokenHash;
    private String familyId;
    private LocalDateTime expiresAt;
    private LocalDateTime replacedAt;
    private LocalDateTime revokedAt;
    private LocalDateTime createdAt;

    /** MyBatis 전용. 우리 코드는 issue()로만 만든다 (Member와 같은 이유). */
    private RefreshToken() {
    }

    /**
     * 새 토큰을 만든다.
     *
     * @param familyId 로그인 묶음 ID. 로그인이면 새 UUID, 재발급이면 이전 토큰의 값을 물려받는다 (S-06)
     * @param ttl      유효 기간 (14일)
     */
    public static RefreshToken issue(long memberId, String tokenHash, String familyId, LocalDateTime now, Duration ttl) {
        RefreshToken token = new RefreshToken();
        token.memberId = memberId;
        token.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
        token.familyId = Objects.requireNonNull(familyId, "familyId");
        token.createdAt = Objects.requireNonNull(now, "now");
        token.expiresAt = now.plus(ttl);
        return token;
    }

    /**
     * 만료됐는지. 만료 시각 "그 순간"부터 만료로 본다.
     * !now.isBefore(expiresAt) = "지금이 만료 시각보다 앞이 아니다" = 지금 ≥ 만료 시각
     */
    public boolean isExpired(LocalDateTime now) {
        return !now.isBefore(expiresAt);
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public boolean isReplaced() {
        return replacedAt != null;
    }

    /**
     * 교체된 지 grace(10초) 이내인지. 이내면 여러 탭이 동시에 재발급한 정상 상황으로 본다 (S-06).
     * 정확히 10초는 "이내"로 본다. 규칙이 "10초가 넘었으면 도난"이라서다.
     * !now.isAfter(replacedAt + 10초) = 지금 ≤ 교체 시각 + 10초
     */
    public boolean isReplacedWithin(LocalDateTime now, Duration grace) {
        return isReplaced() && !now.isAfter(replacedAt.plus(grace));
    }
}
