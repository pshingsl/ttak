package com.ttak.auth.service;

import com.ttak.IntegrationTest;
import com.ttak.TestClockConfiguration;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.time.TestClock;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Refresh Token 규칙 (api.md 4.2, S-06). 이슈 #6 "반드시 테스트": 바뀐 지 9초 → 401만, 11초 → 같은 묶음 전부 무효화.
 *
 * [시간을 움직이는 방법]
 * @IntegrationTest가 진짜 시계 대신 TestClock을 앱에 넣어 준다 (TestClockConfiguration).
 * 그래서 RefreshTokenService도 TestClock을 쓰고, 테스트에서 clock.advance()로 시간을 옮기면 서비스의 "지금"도 바뀐다.
 * TestClock은 모든 통합 테스트가 같이 쓰므로, @BeforeEach에서 시작 시각으로 되돌린다.
 * (안 되돌리면 앞 테스트가 14일 뒤로 옮겨 둔 시각에서 다음 테스트가 시작된다)
 *
 * [★ @Transactional을 쓰지 않는 이유]
 * 이 테스트의 핵심은 "401(예외)을 던져도 묶음 무효화는 DB에 남는다"(noRollbackFor)는 것이다.
 * 테스트에 @Transactional을 붙이면 서비스가 테스트의 트랜잭션 안에서 돌아서, 롤백 여부와 상관없이
 * 테스트가 끝날 때까지 무효화가 보인다. 그러면 noRollbackFor를 지워도 테스트가 통과해 버린다.
 * 그래서 서비스가 자기 트랜잭션을 진짜로 커밋·롤백하게 두고, 데이터는 @AfterEach에서 직접 지운다.
 */
@IntegrationTest
class RefreshTokenServiceTest {

    @Autowired
    private RefreshTokenService refreshTokenService;

    /** 앱에 들어간 TestClock 그 자체. 여기서 움직이면 서비스가 보는 시각도 같이 움직인다. */
    @Autowired
    private TestClock clock;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long memberId;

    @BeforeEach
    void setUp() {
        clock.reset(TestClockConfiguration.START);   // 2026-12-07 10:00:00

        // 토큰의 주인이 될 회원. 외래 키(fk_refresh_token_member) 때문에 회원이 먼저 있어야 한다.
        jdbcTemplate.update("""
                INSERT INTO member (kakao_id, nickname, status, created_at, updated_at)
                VALUES ('rt-test-1', '토큰테스트', 'ACTIVE', '2026-12-07 10:00:00', '2026-12-07 10:00:00')
                """);
        memberId = jdbcTemplate.queryForObject(
                "SELECT member_id FROM member WHERE kakao_id = 'rt-test-1'", Long.class);
    }

    @AfterEach
    void cleanUp() {
        // 외래 키 때문에 토큰을 먼저 지우고 회원을 지운다 (반대로 하면 fk_refresh_token_member가 막음)
        jdbcTemplate.update("DELETE FROM refresh_token WHERE member_id = ?", memberId);
        jdbcTemplate.update("DELETE FROM member WHERE member_id = ?", memberId);
    }

    // =================================================================
    // 발급
    // =================================================================

    @Test
    @DisplayName("[NFR-SEC-02] 발급하면 DB에는 원문이 아니라 SHA-256 해시가 저장되고, 만료는 14일 뒤다")
    void issueStoresHashOnly() {
        String raw = refreshTokenService.issue(memberId);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT token_hash, expires_at FROM refresh_token WHERE member_id = ?", memberId);

        assertThat(raw).hasSize(43);   // 32바이트 → URL 안전 Base64 43자
        assertThat(row.get("token_hash")).isNotEqualTo(raw).isEqualTo(RefreshTokenService.hash(raw));
        assertThat(row.get("expires_at")).isEqualTo(LocalDateTime.of(2026, 12, 21, 10, 0));
    }

    // =================================================================
    // 재발급
    // =================================================================

    @Test
    @DisplayName("[FR-AUTH-02] 재발급하면 새 토큰을 주고, 받은 토큰은 교체됨이 되며, 새 토큰은 같은 묶음이다")
    void rotateIssuesNewTokenInSameFamily() {
        String first = refreshTokenService.issue(memberId);

        RotatedRefreshToken rotated = refreshTokenService.rotate(first);

        assertThat(rotated.memberId()).isEqualTo(memberId);
        assertThat(rotated.refreshToken()).isNotEqualTo(first);
        assertThat(familyOf(first)).isEqualTo(familyOf(rotated.refreshToken()));
        assertThat(replacedAtOf(first)).isNotNull();
    }

    @Test
    @DisplayName("[NFR-SEC-02] 재발급한 새 토큰의 만료는 재발급한 때부터 다시 14일이다 (미는 방식)")
    void rotatedTokenExpiresFourteenDaysFromRotation() {
        String first = refreshTokenService.issue(memberId);

        clock.advance(Duration.ofDays(10));   // 12/17 10:00에 재발급
        String second = refreshTokenService.rotate(first).refreshToken();

        // 첫 토큰의 만료(12/21)를 물려받지 않고, 12/17부터 14일 → 12/31
        assertThat(expiresAtOf(second)).isEqualTo(LocalDateTime.of(2026, 12, 31, 10, 0));
    }

    @Test
    @DisplayName("[FR-AUTH-02] 없는 토큰으로 재발급하면 REFRESH_TOKEN_INVALID")
    void unknownTokenIsInvalid() {
        assertInvalid(() -> refreshTokenService.rotate("no-such-token"));
    }

    @Test
    @DisplayName("[NFR-SEC-02] 14일이 지난 토큰으로 재발급하면 REFRESH_TOKEN_INVALID")
    void expiredTokenIsInvalid() {
        String token = refreshTokenService.issue(memberId);

        clock.advance(Duration.ofDays(14));

        assertInvalid(() -> refreshTokenService.rotate(token));
    }

    // =================================================================
    // 재사용 탐지 (이슈 "반드시 테스트")
    // =================================================================

    @Test
    @DisplayName("[S-06] 교체된 지 9초 된 토큰이 다시 오면 401만 주고, 묶음은 그대로라 새 토큰은 계속 쓸 수 있다")
    void reuseWithin9SecondsDoesNotRevokeFamily() {
        String first = refreshTokenService.issue(memberId);
        String second = refreshTokenService.rotate(first).refreshToken();

        clock.advance(Duration.ofSeconds(9));

        assertInvalid(() -> refreshTokenService.rotate(first));
        assertThat(revokedCount()).isZero();
        // 다른 탭이 받은 second는 여전히 정상이어야 한다
        assertThat(refreshTokenService.rotate(second).memberId()).isEqualTo(memberId);
    }

    @Test
    @DisplayName("[S-06] 정확히 10초는 아직 유예 시간이다 (\"10초가 넘었으면\" 도난)")
    void reuseAtExactly10SecondsIsStillGrace() {
        String first = refreshTokenService.issue(memberId);
        refreshTokenService.rotate(first);

        clock.advance(Duration.ofSeconds(10));

        assertInvalid(() -> refreshTokenService.rotate(first));
        assertThat(revokedCount()).isZero();
    }

    @Test
    @DisplayName("[S-06] 교체된 지 11초 된 토큰이 다시 오면 같은 묶음의 토큰을 모두 무효화하고, 그 결과는 401을 던진 뒤에도 DB에 남는다")
    void reuseAfter11SecondsRevokesWholeFamily() {
        String first = refreshTokenService.issue(memberId);
        String second = refreshTokenService.rotate(first).refreshToken();

        clock.advance(Duration.ofSeconds(11));

        assertInvalid(() -> refreshTokenService.rotate(first));

        // noRollbackFor가 없으면 여기서 0이 나온다 (무효화가 예외와 함께 롤백됨)
        assertThat(revokedCount()).isEqualTo(2);
        // 공격자가 먼저 받았을 수도 있는 second도 끊겨야 한다
        assertInvalid(() -> refreshTokenService.rotate(second));
    }

    @Test
    @DisplayName("[S-06] 한 묶음이 무효화돼도 다른 로그인(다른 묶음)은 영향을 받지 않는다")
    void otherFamilyIsNotAffected() {
        String phoneLogin = refreshTokenService.issue(memberId);       // 휴대폰에서 로그인
        String laptopFirst = refreshTokenService.issue(memberId);      // 노트북에서 로그인 (다른 묶음)
        refreshTokenService.rotate(laptopFirst);

        clock.advance(Duration.ofSeconds(11));
        assertInvalid(() -> refreshTokenService.rotate(laptopFirst));  // 노트북 묶음 무효화

        assertThat(refreshTokenService.rotate(phoneLogin).memberId()).isEqualTo(memberId);
    }

    // =================================================================
    // 로그아웃
    // =================================================================

    @Test
    @DisplayName("[FR-AUTH-03] 로그아웃한 토큰으로는 재발급할 수 없다")
    void logoutRevokes() {
        String token = refreshTokenService.issue(memberId);

        refreshTokenService.logout(token);

        assertInvalid(() -> refreshTokenService.rotate(token));
    }

    @Test
    @DisplayName("[FR-AUTH-03] 없는 토큰으로 로그아웃해도 오류가 나지 않는다")
    void logoutUnknownTokenIsNoOp() {
        refreshTokenService.logout("no-such-token");
    }

    // =================================================================
    // 도우미
    // =================================================================

    /**
     * REFRESH_TOKEN_INVALID로 실패하는지 확인한다.
     * ThrowingCallable: "예외를 던질 수 있는 코드 조각". () -> 서비스.메서드(...) 형태의 람다를 받는다.
     */
    private static void assertInvalid(ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode())
                        .isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
    }

    private String familyOf(String raw) {
        return jdbcTemplate.queryForObject("SELECT family_id FROM refresh_token WHERE token_hash = ?",
                String.class, RefreshTokenService.hash(raw));
    }

    private LocalDateTime replacedAtOf(String raw) {
        return jdbcTemplate.queryForObject("SELECT replaced_at FROM refresh_token WHERE token_hash = ?",
                LocalDateTime.class, RefreshTokenService.hash(raw));
    }

    private LocalDateTime expiresAtOf(String raw) {
        return jdbcTemplate.queryForObject("SELECT expires_at FROM refresh_token WHERE token_hash = ?",
                LocalDateTime.class, RefreshTokenService.hash(raw));
    }

    private int revokedCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM refresh_token WHERE member_id = ? AND revoked_at IS NOT NULL",
                Integer.class, memberId);
    }
}