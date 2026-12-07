package com.ttak.auth.service;

import com.ttak.auth.dto.LoginRequest;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.security.AuthLimitProperties;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.PasswordVerifier;
import com.ttak.common.time.TestClock;
import com.ttak.member.domain.Member;
import com.ttak.member.domain.MemberStatus;
import com.ttak.member.mapper.MemberMapper;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * AuthService 규칙. DB 없이 가짜 객체로, 각 갈림길을 항상 같은 방식으로 확인한다.
 * 실제 API로 전체를 확인하는 건 AuthControllerLoginTest다.
 *
 * 비밀번호 비교의 세부 규칙(가짜 해시로 시간 맞추기, 72바이트 초과는 비교 안 함)은 PasswordVerifierTest가 확인한다.
 * 여기서는 "AuthService가 PasswordVerifier에 무엇을 넘기고, 결과에 따라 어떻게 갈라지는지"만 본다.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";
    private static final String IP = "203.0.113.10";
    private static final LoginRequest REQUEST = new LoginRequest("testuser01", "Test1234!");

    @Mock private MemberMapper memberMapper;
    @Mock private PasswordVerifier passwordVerifier;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private JwtProvider jwtProvider;
    @Mock private LoginAttemptLimiter loginAttemptLimiter;

    private final TestClock clock = TestClock.at("2026-12-08T10:00:00");

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(memberMapper, passwordVerifier, refreshTokenService, jwtProvider, clock,
                loginAttemptLimiter);
    }

    // ---------------------------------------------------------------
    // 로그인 실패
    // ---------------------------------------------------------------

    @Test
    @DisplayName("[API 4.1] 없는 아이디는 해시 자리에 null을 넘겨 비교를 맡긴다 (가짜 해시 비교는 PasswordVerifier 담당)")
    void unknownLoginIdIsVerifiedWithNullHash() {
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.empty());
        given(passwordVerifier.matches("Test1234!", null)).willReturn(false);

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.INVALID_CREDENTIALS);

        // 비교를 "건너뛰지" 않았는지가 핵심. 건너뛰면 응답 시간으로 아이디 유무가 드러난다
        verify(passwordVerifier).matches("Test1234!", null);
    }

    @Test
    @DisplayName("[API 4.1] 비밀번호가 틀리면 없는 아이디와 같은 INVALID_CREDENTIALS이고, 토큰을 만들지 않는다")
    void wrongPasswordIsInvalidCredentials() {
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.of(activeMember()));
        given(passwordVerifier.matches("Test1234!", HASH)).willReturn(false);

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.INVALID_CREDENTIALS);

        verify(refreshTokenService, never()).issue(anyLong());
    }

    @Test
    @DisplayName("[API 4.1] 탈퇴 회원도 비밀번호가 틀리면 INVALID_CREDENTIALS (모르는 사람에게는 탈퇴 사실을 숨김)")
    void withdrawnMemberWithWrongPasswordGetsInvalidCredentials() {
        Member withdrawn = activeMember();
        markWithdrawn(withdrawn);
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.of(withdrawn));
        given(passwordVerifier.matches("Test1234!", HASH)).willReturn(false);

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    @DisplayName("[API 4.1] 탈퇴 회원이 비밀번호를 맞히면 MEMBER_WITHDRAWN이고, 토큰을 만들지 않는다")
    void withdrawnMemberWithCorrectPasswordGetsWithdrawn() {
        Member withdrawn = activeMember();
        markWithdrawn(withdrawn);
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.of(withdrawn));
        given(passwordVerifier.matches("Test1234!", HASH)).willReturn(true);

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.MEMBER_WITHDRAWN);

        verify(refreshTokenService, never()).issue(anyLong());
        verify(memberMapper, never()).updateLastLoginAt(anyLong(), any());
    }

    @Test
    @DisplayName("[API 4.1] 72바이트를 넘는 비밀번호도 일반 실패와 똑같이 INVALID_CREDENTIALS이고, 실패로 센다")
    void passwordOver72BytesIsCountedAsFailure() {
        LoginRequest longPassword = new LoginRequest("testuser01", "가".repeat(25));   // 75바이트
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.of(activeMember()));
        given(passwordVerifier.matches("가".repeat(25), HASH)).willReturn(false);    // 실제 PasswordVerifier도 false

        assertErrorCode(() -> authService.login(longPassword, IP), ErrorCode.INVALID_CREDENTIALS);

        verify(loginAttemptLimiter).recordFailure("testuser01", IP);
    }

    // ---------------------------------------------------------------
    // 로그인 성공
    // ---------------------------------------------------------------

    @Test
    @DisplayName("[FR-AUTH-06] 로그인에 성공하면 마지막 로그인 시각을 Clock 시각으로 기록하고 Refresh Token을 발급한다")
    void successfulLoginRecordsTimeAndIssuesRefreshToken() {
        givenSuccessfulLogin();

        IssuedTokens tokens = authService.login(REQUEST, IP);

        assertThat(tokens.refreshToken()).isEqualTo("raw-refresh-token");
        assertThat(tokens.body().accessToken()).isEqualTo("access-token");
        assertThat(tokens.body().expiresIn()).isEqualTo(1800);
        verify(memberMapper).updateLastLoginAt(eq(1L), eq(LocalDateTime.of(2026, 12, 8, 10, 0)));
    }

    // ---------------------------------------------------------------
    // 재발급
    // ---------------------------------------------------------------

    @Test
    @DisplayName("[API 4.2] 쿠키가 없으면 재발급은 REFRESH_TOKEN_INVALID")
    void refreshWithoutCookieIsInvalid() {
        assertErrorCode(() -> authService.refresh(null), ErrorCode.REFRESH_TOKEN_INVALID);
    }

    // ---------------------------------------------------------------
    // 로그인 시도 제한 (S-02)
    // ---------------------------------------------------------------

    @Test
    @DisplayName("[S-02] 잠겨 있으면 DB 조회도 비밀번호 비교도 하지 않고 TOO_MANY_LOGIN_ATTEMPTS")
    void lockedLoginIsRejectedBeforeAnyWork() {
        willThrow(new BusinessException(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS))
                .given(loginAttemptLimiter).checkNotLocked("testuser01", IP);

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);

        verify(memberMapper, never()).findByLoginId(anyString());
        // 두 번째 인자는 null일 수도 있어서 anyString()이 아니라 any()를 쓴다 (anyString()은 null과 맞지 않음)
        verify(passwordVerifier, never()).matches(anyString(), any());
    }

    @Test
    @DisplayName("[S-02] 비밀번호가 틀리면 실패를 하나 센다 (없는 아이디도 똑같이)")
    void failureIsRecorded() {
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.empty());
        given(passwordVerifier.matches("Test1234!", null)).willReturn(false);

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.INVALID_CREDENTIALS);

        verify(loginAttemptLimiter).recordFailure("testuser01", IP);
    }

    @Test
    @DisplayName("[S-02] 비밀번호가 맞으면 실패 기록을 지운다")
    void successResetsFailures() {
        givenSuccessfulLogin();

        authService.login(REQUEST, IP);

        verify(loginAttemptLimiter).recordSuccess("testuser01", IP);
    }

    // ---------------------------------------------------------------
    // 정책 값 (application.yml)
    // ---------------------------------------------------------------

    /** application.yml의 ttak.auth-limit만 읽어 오는 아주 작은 설정 */
    @EnableConfigurationProperties(AuthLimitProperties.class)
    static class TestConfig {
    }

    @Test
    @DisplayName("[S-02] application.yml의 제한 값은 5회, 15분, 1분 20회다")
    void productionValuesMatchPolicy() {
        new ApplicationContextRunner()
                // application.yml을 실제 앱처럼 읽게 한다 (프로필은 지정하지 않음 → test 설정이 섞이지 않음)
                .withInitializer(context -> ConfigDataEnvironmentPostProcessor.applyTo(context.getEnvironment()))
                .withUserConfiguration(TestConfig.class)
                .run(context -> {
                    AuthLimitProperties properties = context.getBean(AuthLimitProperties.class);
                    assertThat(properties.loginMaxFailures()).isEqualTo(5);
                    assertThat(properties.loginLockDuration()).isEqualTo(Duration.ofMinutes(15));
                    assertThat(properties.requestsPerMinute()).isEqualTo(20);
                });
    }

    // ---------------------------------------------------------------
    // 도우미
    // ---------------------------------------------------------------

    /** 로그인 성공에 필요한 가짜 동작을 한 번에 정한다 (성공 테스트 두 곳에서 같이 씀) */
    private void givenSuccessfulLogin() {
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.of(activeMember()));
        given(passwordVerifier.matches("Test1234!", HASH)).willReturn(true);
        given(refreshTokenService.issue(anyLong())).willReturn("raw-refresh-token");
        given(jwtProvider.createAccessToken(any())).willReturn("access-token");
        given(jwtProvider.accessTokenTtl()).willReturn(Duration.ofMinutes(30));
    }

    /** DB에서 읽어 온 것처럼 memberId가 채워진 정상 회원 */
    private static Member activeMember() {
        Member member = Member.signUpWithLoginId("testuser01", HASH, "테스트회원", LocalDateTime.of(2026, 12, 1, 0, 0));
        ReflectionTestUtils.setField(member, "memberId", 1L);
        return member;
    }

    /**
     * 탈퇴 기능(FR-AUTH-08)은 아직 없어서, 테스트에서만 필드를 직접 바꾼다.
     * ReflectionTestUtils: Spring 테스트 도구. private 필드에 값을 강제로 넣는다. 운영 코드에서는 쓰지 않는다.
     */
    private static void markWithdrawn(Member member) {
        ReflectionTestUtils.setField(member, "status", MemberStatus.WITHDRAWN);
    }

    private static void assertErrorCode(ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(expected));
    }
}