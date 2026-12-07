package com.ttak.auth.service;

import com.ttak.auth.dto.LoginRequest;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.security.AuthLimitProperties;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.time.TestClock;
import com.ttak.member.domain.Member;
import com.ttak.member.mapper.MemberMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * AuthService 규칙. DB 없이 가짜 객체로, 각 갈림길을 항상 같은 방식으로 확인한다.
 * 실제 API로 전체를 확인하는 건 AuthControllerLoginTest다.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";
    private static final String DUMMY_HASH = "$2a$10$dummydummydummydummydummydummydummydummydummydummy0";
    private static final LoginRequest REQUEST = new LoginRequest("testuser01", "Test1234!");

    @Mock private MemberMapper memberMapper;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private JwtProvider jwtProvider;
    @Mock private LoginAttemptLimiter loginAttemptLimiter;

    private static final String IP = "203.0.113.10";
    private final TestClock clock = TestClock.at("2026-12-08T10:00:00");

    private AuthService authService;

    @BeforeEach
    void setUp() {
        // 생성자가 가짜 해시를 만들 때 encode()를 부르므로, 그 결과를 먼저 정해 둔다
        given(passwordEncoder.encode(anyString())).willReturn(DUMMY_HASH);
        authService = new AuthService(memberMapper, passwordEncoder, refreshTokenService, jwtProvider, clock, loginAttemptLimiter);
    }

    @Test
    @DisplayName("[API 4.1] 없는 아이디도 가짜 해시로 비밀번호 비교를 한다 (응답 시간으로 아이디가 드러나지 않게)")
    void unknownLoginIdStillComparesPassword() {
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.empty());

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.INVALID_CREDENTIALS);

        // 비교를 "건너뛰지" 않았는지가 핵심
        verify(passwordEncoder).matches("Test1234!", DUMMY_HASH);
    }

    @Test
    @DisplayName("[API 4.1] 비밀번호가 틀리면 없는 아이디와 같은 INVALID_CREDENTIALS이고, 토큰을 만들지 않는다")
    void wrongPasswordIsInvalidCredentials() {
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.of(activeMember()));
        given(passwordEncoder.matches("Test1234!", HASH)).willReturn(false);

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.INVALID_CREDENTIALS);

        verify(refreshTokenService, never()).issue(anyLong());
    }

    @Test
    @DisplayName("[API 4.1] 탈퇴 회원은 비밀번호가 맞아야 MEMBER_WITHDRAWN을 받는다 (모르는 사람에게는 탈퇴 사실을 숨김)")
    void withdrawnMemberWithWrongPasswordGetsInvalidCredentials() {
        Member withdrawn = activeMember();
        markWithdrawn(withdrawn);
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.of(withdrawn));
        given(passwordEncoder.matches("Test1234!", HASH)).willReturn(false);

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.INVALID_CREDENTIALS);
    }

    @Test
    @DisplayName("[API 4.1] BCrypt가 다룰 수 없는 72바이트 초과 비밀번호는 비교하지 않고 INVALID_CREDENTIALS")
    void passwordOver72BytesIsRejectedWithoutComparing() {
        LoginRequest longPassword = new LoginRequest("testuser01", "가".repeat(25));   // 75바이트

        assertErrorCode(() -> authService.login(longPassword, IP), ErrorCode.INVALID_CREDENTIALS);

        verify(memberMapper, never()).findByLoginId(anyString());
    }

    @Test
    @DisplayName("[FR-AUTH-06] 로그인에 성공하면 마지막 로그인 시각을 Clock 시각으로 기록하고 Refresh Token을 발급한다")
    void successfulLoginRecordsTimeAndIssuesRefreshToken() {
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.of(activeMember()));
        given(passwordEncoder.matches("Test1234!", HASH)).willReturn(true);
        given(refreshTokenService.issue(anyLong())).willReturn("raw-refresh-token");
        given(jwtProvider.createAccessToken(org.mockito.ArgumentMatchers.any())).willReturn("access-token");
        given(jwtProvider.accessTokenTtl()).willReturn(java.time.Duration.ofMinutes(30));

        IssuedTokens tokens = authService.login(REQUEST, IP);

        assertThat(tokens.refreshToken()).isEqualTo("raw-refresh-token");
        assertThat(tokens.body().accessToken()).isEqualTo("access-token");
        assertThat(tokens.body().expiresIn()).isEqualTo(1800);
        verify(memberMapper).updateLastLoginAt(anyLong(), org.mockito.ArgumentMatchers.eq(LocalDateTime.of(2026, 12, 8, 10, 0)));
    }

    @Test
    @DisplayName("[API 4.2] 쿠키가 없으면 재발급은 REFRESH_TOKEN_INVALID")
    void refreshWithoutCookieIsInvalid() {
        assertErrorCode(() -> authService.refresh(null), ErrorCode.REFRESH_TOKEN_INVALID);
    }

    @Test
    @DisplayName("[S-02] 잠겨 있으면 DB 조회도 비밀번호 비교도 하지 않고 TOO_MANY_LOGIN_ATTEMPTS")
    void lockedLoginIsRejectedBeforeAnyWork() {
        willThrow(new BusinessException(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS))
                .given(loginAttemptLimiter).checkNotLocked("testuser01", IP);

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);

        verify(memberMapper, never()).findByLoginId(anyString());
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    @DisplayName("[S-02] 비밀번호가 틀리면 실패를 하나 센다 (없는 아이디도 똑같이)")
    void failureIsRecorded() {
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.empty());

        assertErrorCode(() -> authService.login(REQUEST, IP), ErrorCode.INVALID_CREDENTIALS);

        verify(loginAttemptLimiter).recordFailure("testuser01", IP);
    }

    @Test
    @DisplayName("[S-02] 비밀번호가 맞으면 실패 기록을 지운다")
    void successResetsFailures() {
        given(memberMapper.findByLoginId("testuser01")).willReturn(Optional.of(activeMember()));
        given(passwordEncoder.matches("Test1234!", HASH)).willReturn(true);
        given(refreshTokenService.issue(anyLong())).willReturn("raw");
        given(jwtProvider.createAccessToken(org.mockito.ArgumentMatchers.any())).willReturn("access");
        given(jwtProvider.accessTokenTtl()).willReturn(java.time.Duration.ofMinutes(30));

        authService.login(REQUEST, IP);

        verify(loginAttemptLimiter).recordSuccess("testuser01", IP);
    }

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

    /** DB에서 읽어 온 것처럼 memberId가 채워진 정상 회원 */
    private static Member activeMember() {
        Member member = Member.signUpWithLoginId("testuser01", HASH, "테스트회원", LocalDateTime.of(2026, 12, 1, 0, 0));
        org.springframework.test.util.ReflectionTestUtils.setField(member, "memberId", 1L);
        return member;
    }

    /**
     * 탈퇴 기능(FR-AUTH-08)은 아직 없어서, 테스트에서만 필드를 직접 바꾼다.
     * ReflectionTestUtils: Spring 테스트 도구. private 필드에 값을 강제로 넣는다. 운영 코드에서는 쓰지 않는다.
     */
    private static void markWithdrawn(Member member) {
        org.springframework.test.util.ReflectionTestUtils.setField(member, "status",
                com.ttak.member.domain.MemberStatus.WITHDRAWN);
    }

    private static void assertErrorCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(expected));
    }
}