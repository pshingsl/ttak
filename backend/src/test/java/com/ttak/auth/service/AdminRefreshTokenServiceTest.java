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
 * 관리자 Refresh Token 규칙 (F-0 결정 C, 2027-01-01 결정, api.md 4.2-2).
 *
 * 회원 것(RefreshTokenServiceTest)과 같은 재사용 탐지 규칙에 더해, 관리자만의 규칙을 확인한다:
 * **로그인부터 8시간. 재발급해도 늘어나지 않는다.**
 *
 * @Transactional을 쓰지 않는 이유도 회원 것과 같다: "401을 던져도 묶음 무효화가 DB에 남는다"(noRollbackFor)를
 * 확인하려면 서비스가 자기 트랜잭션을 진짜로 커밋·롤백해야 한다. 데이터는 @AfterEach에서 지운다.
 * 시작 시각은 TestClockConfiguration.START = 2026-12-07 10:00:00
 */
@IntegrationTest
class AdminRefreshTokenServiceTest {

    @Autowired private AdminRefreshTokenService service;
    @Autowired private TestClock clock;
    @Autowired private JdbcTemplate jdbcTemplate;

    private long adminId;

    @BeforeEach
    void setUp() {
        clock.reset(TestClockConfiguration.START);
        // 외래 키(fk_admin_refresh_token_admin) 때문에 관리자가 먼저 있어야 한다. 해시는 가짜 값 (비교하지 않음)
        jdbcTemplate.update("""
                INSERT INTO admin (login_id, password_hash, name, created_at)
                VALUES ('art-test-admin', '$2a$10$fakehashfakehashfakehash', '토큰테스트관리자', '2026-12-07 10:00:00')
                """);
        adminId = jdbcTemplate.queryForObject("SELECT admin_id FROM admin WHERE login_id = 'art-test-admin'", Long.class);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM admin_refresh_token WHERE admin_id = ?", adminId);
        jdbcTemplate.update("DELETE FROM admin WHERE admin_id = ?", adminId);
    }

    // =================================================================
    // 발급과 만료 (관리자만의 규칙)
    // =================================================================

    @Test
    @DisplayName("[결정 C] 로그인하면 해시만 저장하고, 만료는 8시간 뒤, 쿠키 Max-Age도 8시간이다")
    void issueExpiresInEightHours() {
        AdminRefreshTokenGrant grant = service.issue(adminId);

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT token_hash, expires_at FROM admin_refresh_token WHERE admin_id = ?", adminId);
        assertThat(grant.refreshToken()).hasSize(43);
        assertThat(row.get("token_hash")).isNotEqualTo(grant.refreshToken()).isEqualTo(RefreshTokenService.hash(grant.refreshToken()));
        assertThat(row.get("expires_at")).isEqualTo(LocalDateTime.of(2026, 12, 7, 18, 0));
        assertThat(grant.maxAge()).isEqualTo(Duration.ofHours(8));
        assertThat(grant.adminId()).isEqualTo(adminId);
    }

    @Test
    @DisplayName("[결정 C] ★ 재발급한 새 토큰은 만료 시각을 물려받는다 (3시간 뒤 재발급 → 여전히 18:00, Max-Age 5시간)")
    void rotationDoesNotExtendExpiry() {
        String first = service.issue(adminId).refreshToken();

        clock.advance(Duration.ofHours(3));
        AdminRefreshTokenGrant second = service.rotate(first);

        // now + 8시간으로 바꾸면 21:00이 되어 실패한다
        assertThat(expiresAtOf(second.refreshToken())).isEqualTo(LocalDateTime.of(2026, 12, 7, 18, 0));
        assertThat(second.maxAge()).isEqualTo(Duration.ofHours(5));
        assertThat(familyOf(second.refreshToken())).isEqualTo(familyOf(first));
    }

    @Test
    @DisplayName("[결정 C] 계속 재발급해도 로그인부터 8시간이 되면 끝난다")
    void expiresEightHoursAfterLoginEvenIfRotated() {
        String token = service.issue(adminId).refreshToken();
        for (int i = 0; i < 15; i++) {          // 30분마다 재발급 (Access Token 만료 주기)
            clock.advance(Duration.ofMinutes(30));
            token = service.rotate(token).refreshToken();
        }
        // 지금 17:30. 30분 더 가면 18:00 = 만료 시각 "그 순간"부터 만료
        clock.advance(Duration.ofMinutes(30));
        String last = token;
        assertInvalid(() -> service.rotate(last));
    }

    // =================================================================
    // 재사용 탐지 (회원과 같은 규칙)
    // =================================================================

    @Test
    @DisplayName("[S-06] 교체된 지 9초 된 토큰이 다시 오면 401만, 새 토큰은 계속 쓸 수 있다")
    void reuseWithinGraceKeepsFamily() {
        String first = service.issue(adminId).refreshToken();
        String second = service.rotate(first).refreshToken();

        clock.advance(Duration.ofSeconds(9));

        assertInvalid(() -> service.rotate(first));
        assertThat(revokedCount()).isZero();
        assertThat(service.rotate(second).adminId()).isEqualTo(adminId);
    }

    @Test
    @DisplayName("[S-06] 교체된 지 11초 된 토큰이 다시 오면 묶음 전체를 무효화하고, 401을 던진 뒤에도 DB에 남는다")
    void reuseAfterGraceRevokesFamily() {
        String first = service.issue(adminId).refreshToken();
        String second = service.rotate(first).refreshToken();

        clock.advance(Duration.ofSeconds(11));

        assertInvalid(() -> service.rotate(first));
        assertThat(revokedCount()).isEqualTo(2);       // noRollbackFor가 없으면 0
        assertInvalid(() -> service.rotate(second));
    }

    @Test
    @DisplayName("[S-06] 다른 로그인(다른 묶음)은 영향을 받지 않는다")
    void otherFamilyIsNotAffected() {
        String officePc = service.issue(adminId).refreshToken();
        String laptopFirst = service.issue(adminId).refreshToken();
        service.rotate(laptopFirst);

        clock.advance(Duration.ofSeconds(11));
        assertInvalid(() -> service.rotate(laptopFirst));

        assertThat(service.rotate(officePc).adminId()).isEqualTo(adminId);
    }

    @Test
    @DisplayName("[API 4.2-2] 없는 토큰으로는 재발급할 수 없다")
    void unknownTokenIsInvalid() {
        assertInvalid(() -> service.rotate("no-such-token"));
    }

    // =================================================================
    // 로그아웃
    // =================================================================

    @Test
    @DisplayName("[결정 C] 로그아웃한 토큰으로는 재발급할 수 없고, 없는 토큰으로 로그아웃해도 오류가 나지 않는다")
    void logoutRevokes() {
        String token = service.issue(adminId).refreshToken();

        service.logout(token);
        service.logout("no-such-token");

        assertInvalid(() -> service.rotate(token));
    }

    // =================================================================
    // 도우미
    // =================================================================

    private static void assertInvalid(ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.REFRESH_TOKEN_INVALID));
    }

    private String familyOf(String raw) {
        return jdbcTemplate.queryForObject("SELECT family_id FROM admin_refresh_token WHERE token_hash = ?",
                String.class, RefreshTokenService.hash(raw));
    }

    private LocalDateTime expiresAtOf(String raw) {
        return jdbcTemplate.queryForObject("SELECT expires_at FROM admin_refresh_token WHERE token_hash = ?",
                LocalDateTime.class, RefreshTokenService.hash(raw));
    }

    private int revokedCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM admin_refresh_token WHERE admin_id = ? AND revoked_at IS NOT NULL",
                Integer.class, adminId);
    }
}