package com.ttak.auth.service;

import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.auth.dto.AdminTokenResponse;
import com.ttak.auth.dto.LoginRequest;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.security.AuthLimitProperties;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.PasswordVerifier;
import com.ttak.common.security.UserType;
import com.ttak.common.time.TestClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 관리자 로그인 규칙 (FR-AUTH-04, api.md 3.1).
 *
 * 잠금은 진짜 LoginAttemptLimiter를 쓴다. "admin:" 키가 회원 키와 섞이지 않는지는
 * 가짜(Mock)로는 확인할 수 없고, 진짜 잠금 장치에 회원 실패와 관리자 실패를 넣어 봐야 알 수 있기 때문이다.
 * DB(매퍼), 비밀번호 비교, 토큰 발급은 가짜로 둔다. 이 테스트가 보려는 것이 아니다.
 */
@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class AdminAuthServiceTest {

    private static final String LOGIN_ID = "admin01";
    private static final String PASSWORD = "admin-password-123";
    private static final String HASH = "$2a$10$adminhash";
    private static final String IP = "203.0.113.10";

    @Mock private AdminMapper adminMapper;
    @Mock private PasswordVerifier passwordVerifier;
    @Mock private JwtProvider jwtProvider;
    @Mock private AdminRefreshTokenService adminRefreshTokenService;

    /** 실제 정책과 같은 값: 5번 실패하면 15분 잠금 */
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(
            new AuthLimitProperties(5, Duration.ofMinutes(15), 20, 100_000),
            TestClock.at("2026-12-08T10:00:00"));

    private AdminAuthService adminAuthService;

    @BeforeEach
    void setUp() {
        adminAuthService = new AdminAuthService(adminMapper, passwordVerifier, jwtProvider, limiter, adminRefreshTokenService);
    }

    @Test
    @DisplayName("[FR-AUTH-04] 비밀번호가 맞으면 ADMIN 종류의 토큰과 관리자 이름, 쿠키로 보낼 Refresh Token(8시간)을 준다")
    void loginSucceeds() {
        givenAdmin(1L, "테스트관리자");
        given(passwordVerifier.matches(PASSWORD, HASH)).willReturn(true);
        given(jwtProvider.createAccessToken(any())).willReturn("admin-access-token");
        given(jwtProvider.accessTokenTtl()).willReturn(Duration.ofMinutes(30));
        given(adminRefreshTokenService.issue(1L))
                .willReturn(new AdminRefreshTokenGrant(1L, "admin-refresh-raw", Duration.ofHours(8)));

        AdminIssuedTokens issued = adminAuthService.login(new LoginRequest(LOGIN_ID, PASSWORD), IP);
        AdminTokenResponse response = issued.body();

        assertThat(issued.refreshToken()).isEqualTo("admin-refresh-raw");
        assertThat(issued.refreshTokenMaxAge()).isEqualTo(Duration.ofHours(8));
        assertThat(response.accessToken()).isEqualTo("admin-access-token");
        assertThat(response.expiresIn()).isEqualTo(1800);
        assertThat(response.admin().name()).isEqualTo("테스트관리자");
        // 회원(MEMBER)이 아니라 관리자(ADMIN) 토큰을 만들었는지. 바뀌면 관리자가 회원 API를 쓰게 된다
        verify(jwtProvider).createAccessToken(new AuthUser(1L, UserType.ADMIN));
    }

    @Test
    @DisplayName("[API 4.1] 없는 관리자 아이디도 비밀번호 비교는 하고(시간 맞추기), INVALID_CREDENTIALS")
    void unknownLoginIdIsInvalidCredentials() {
        given(adminMapper.findByLoginId(LOGIN_ID)).willReturn(Optional.empty());

        assertErrorCode(() -> adminAuthService.login(new LoginRequest(LOGIN_ID, PASSWORD), IP),
                ErrorCode.INVALID_CREDENTIALS);

        // 해시가 없다는 뜻으로 null을 넘긴다. PasswordVerifier가 가짜 해시로 비교한다 (PasswordVerifierTest)
        verify(passwordVerifier).matches(PASSWORD, null);
        // 실패하면 Refresh Token을 만들지 않는다
        verify(adminRefreshTokenService, never()).issue(anyLong());
    }

    @Test
    @DisplayName("[S-02] 관리자 로그인을 5번 틀리면 잠기고, 맞는 비밀번호여도 TOO_MANY_LOGIN_ATTEMPTS")
    void fiveFailuresLockAdmin() {
        givenAdmin(1L, "테스트관리자");
        given(passwordVerifier.matches(anyString(), any())).willReturn(false);

        for (int i = 0; i < 5; i++) {
            // 람다는 바뀌지 않는 변수만 쓸 수 있다. i는 i++로 계속 바뀌어서 람다 안에서 직접 쓸 수 없다.
            // 그래서 반복할 때마다 요청을 먼저 만든다. request는 만든 뒤로 바뀌지 않으므로 람다에서 쓸 수 있다.
            LoginRequest wrongRequest = new LoginRequest(LOGIN_ID, "wrong-password-" + i);
            assertErrorCode(() -> adminAuthService.login(wrongRequest, IP), ErrorCode.INVALID_CREDENTIALS);
        }

        assertErrorCode(() -> adminAuthService.login(new LoginRequest(LOGIN_ID, PASSWORD), IP),
                ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);
    }

    @Test
    @DisplayName("[S-02] 같은 문자열의 회원 아이디가 잠겨도 관리자는 잠기지 않는다 (키 앞의 \"admin:\")")
    void memberLockDoesNotLockAdmin() {
        // 회원 로그인(AuthService)이 "admin01"로 5번 실패한 상황. 회원 쪽은 아이디를 그대로 키로 쓴다
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure(LOGIN_ID, IP);
        }

        givenAdmin(1L, "테스트관리자");
        given(passwordVerifier.matches(PASSWORD, HASH)).willReturn(true);
        given(jwtProvider.createAccessToken(any())).willReturn("admin-access-token");
        given(jwtProvider.accessTokenTtl()).willReturn(Duration.ofMinutes(30));
        given(adminRefreshTokenService.issue(1L))
                .willReturn(new AdminRefreshTokenGrant(1L, "admin-refresh-raw", Duration.ofHours(8)));

        // "admin:"을 지우면 관리자 키도 "admin01"이 되어 여기서 TOO_MANY_LOGIN_ATTEMPTS가 난다
        assertThat(adminAuthService.login(new LoginRequest(LOGIN_ID, PASSWORD), IP).body().accessToken())
                .isEqualTo("admin-access-token");
    }

    @Test
    @DisplayName("[S-02] 잠긴 동안에는 DB도 보지 않고 바로 거부한다")
    void lockedLoginDoesNotTouchDatabase() {
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure("admin:" + LOGIN_ID, IP);
        }

        assertErrorCode(() -> adminAuthService.login(new LoginRequest(LOGIN_ID, PASSWORD), IP),
                ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);

        verify(adminMapper, never()).findByLoginId(anyString());
        verify(passwordVerifier, never()).matches(anyString(), any());
    }

    @Test
    @DisplayName("[NFR-SEC-08] 관리자 로그인 실패는 IP와 함께 WARN으로 남고, 아이디·비밀번호는 남지 않는다")
    void failureIsLoggedWithoutSecrets(CapturedOutput output) {
        given(adminMapper.findByLoginId(LOGIN_ID)).willReturn(Optional.empty());

        assertErrorCode(() -> adminAuthService.login(new LoginRequest(LOGIN_ID, PASSWORD), IP),
                ErrorCode.INVALID_CREDENTIALS);

        assertThat(output).contains("관리자 로그인 실패", IP);
        assertThat(output).doesNotContain(LOGIN_ID, PASSWORD);
    }

    // =================================================================
    // 재발급·로그아웃 (F-0 결정 C)
    // =================================================================

    @Test
    @DisplayName("[API 4.2-2] 재발급하면 새 ADMIN 토큰과 관리자 이름을 주고, 쿠키 남은 시간은 서비스 값 그대로다")
    void refreshIssuesNewAdminToken() {
        Admin admin = mock(Admin.class);
        given(admin.getAdminId()).willReturn(1L);
        given(admin.getName()).willReturn("테스트관리자");
        given(adminRefreshTokenService.rotate("old-raw"))
                .willReturn(new AdminRefreshTokenGrant(1L, "new-raw", Duration.ofHours(5)));
        given(adminMapper.findById(1L)).willReturn(Optional.of(admin));
        given(jwtProvider.createAccessToken(new AuthUser(1L, UserType.ADMIN))).willReturn("new-access-token");
        given(jwtProvider.accessTokenTtl()).willReturn(Duration.ofMinutes(30));

        AdminIssuedTokens issued = adminAuthService.refresh("old-raw");

        assertThat(issued.body().accessToken()).isEqualTo("new-access-token");
        assertThat(issued.body().admin().name()).isEqualTo("테스트관리자");
        assertThat(issued.refreshToken()).isEqualTo("new-raw");
        assertThat(issued.refreshTokenMaxAge()).isEqualTo(Duration.ofHours(5));
    }

    @Test
    @DisplayName("[API 4.2-2] 쿠키가 없으면(null, 빈 값) 서비스에 묻지 않고 REFRESH_TOKEN_INVALID")
    void refreshWithoutCookieIsInvalid() {
        assertErrorCode(() -> adminAuthService.refresh(null), ErrorCode.REFRESH_TOKEN_INVALID);
        assertErrorCode(() -> adminAuthService.refresh(" "), ErrorCode.REFRESH_TOKEN_INVALID);
        verify(adminRefreshTokenService, never()).rotate(anyString());
    }

    @Test
    @DisplayName("[결정 C] 로그아웃은 쿠키가 있으면 묶음을 끊고, 없으면 아무것도 하지 않는다 (오류 없음)")
    void logoutRevokesOnlyWhenCookiePresent() {
        adminAuthService.logout(null);
        verify(adminRefreshTokenService, never()).logout(anyString());

        adminAuthService.logout("raw");
        verify(adminRefreshTokenService).logout("raw");
    }

    /**
     * DB에서 읽은 관리자처럼 adminId까지 있는 Admin.
     * Admin.create()로 만들면 저장 전이라 adminId가 null이고, AdminSummary의 long에 넣다가 NPE가 난다
     * (MemberServiceTest와 같은 이유). 그래서 mock으로 흉내 낸다.
     * lenient: 실패 테스트에서는 이름·ID를 꺼내지 않는다. "준비했는데 안 쓴 값"이라고 Mockito가 실패시키지 않게.
     */
    private void givenAdmin(long adminId, String name) {
        Admin admin = mock(Admin.class);
        lenient().when(admin.getAdminId()).thenReturn(adminId);
        lenient().when(admin.getName()).thenReturn(name);
        lenient().when(admin.getPasswordHash()).thenReturn(HASH);
        given(adminMapper.findByLoginId(LOGIN_ID)).willReturn(Optional.of(admin));
    }

    private static void assertErrorCode(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(expected));
    }
}