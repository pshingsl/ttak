package com.ttak.common.security;

import com.ttak.common.time.TestClock;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JwtProvider 단위 테스트. Spring 없이 객체를 직접 만들어 빠르게 확인한다.
 *
 * 핵심은 "막아야 할 토큰을 정말 막는가"다.
 * 정상 토큰이 통과하는 건 당연하고, 공격자가 만들 수 있는 이상한 토큰이 하나라도 통과하면
 * 남의 계정이나 관리자 권한으로 들어올 수 있다.
 */
class JwtProviderTest {

    private static final String SECRET = "test-only-jwt-secret-not-used-anywhere-else-0000000000";

    /** 2026-12-07 10:00:00(서울)에 멈춘 시계. 테스트마다 새로 만들어진다 (JUnit은 테스트마다 객체를 새로 만듦). */
    private final TestClock clock = TestClock.at("2026-12-07T10:00:00");

    private final JwtProvider jwtProvider =
            new JwtProvider(new JwtProperties(SECRET, Duration.ofMinutes(30)), clock);

    // =================================================================
    // 정상 토큰
    // =================================================================

    @Test
    @DisplayName("[NFR-SEC-02] 회원 토큰을 만들고 검사하면 같은 회원이 나온다")
    void memberTokenRoundTrip() {
        String token = jwtProvider.createAccessToken(new AuthUser(1L, UserType.MEMBER));

        assertThat(jwtProvider.parse(token)).contains(new AuthUser(1L, UserType.MEMBER));
    }

    @Test
    @DisplayName("[FR-AUTH-04] 관리자 토큰을 만들고 검사하면 같은 관리자가 나온다")
    void adminTokenRoundTrip() {
        String token = jwtProvider.createAccessToken(new AuthUser(7L, UserType.ADMIN));

        assertThat(jwtProvider.parse(token)).contains(new AuthUser(7L, UserType.ADMIN));
    }

    // =================================================================
    // 만료 (TestClock으로 시간을 움직여서 확인)
    // =================================================================

    @Test
    @DisplayName("[NFR-SEC-02] 발급하고 29분 59초 뒤에는 아직 쓸 수 있다")
    void tokenIsValidJustBeforeExpiry() {
        String token = jwtProvider.createAccessToken(new AuthUser(1L, UserType.MEMBER));

        clock.advance(Duration.ofMinutes(29).plusSeconds(59));

        assertThat(jwtProvider.parse(token)).isPresent();
    }

    @Test
    @DisplayName("[NFR-SEC-02] 발급하고 30분 1초 뒤에는 만료되어 쓸 수 없다")
    void tokenIsExpiredAfter30Minutes() {
        String token = jwtProvider.createAccessToken(new AuthUser(1L, UserType.MEMBER));

        clock.advance(Duration.ofMinutes(30).plusSeconds(1));

        assertThat(jwtProvider.parse(token)).isEmpty();
    }

    // =================================================================
    // 공격자가 만들 수 있는 토큰
    // =================================================================

    @Test
    @DisplayName("[보안] 다른 비밀키로 서명한 토큰은 거부한다")
    void tokenSignedWithOtherSecretIsRejected() {
        // 공격자가 자기 비밀키로 "관리자" 토큰을 만든 상황
        JwtProvider attacker = new JwtProvider(
                new JwtProperties("attacker-secret-attacker-secret-0000", Duration.ofMinutes(30)), clock);
        String forged = attacker.createAccessToken(new AuthUser(1L, UserType.ADMIN));

        assertThat(jwtProvider.parse(forged)).isEmpty();
    }

    @Test
    @DisplayName("[보안] 정상 회원 토큰의 내용을 '관리자'로 바꾸면 서명이 맞지 않아 거부한다")
    void tamperedPayloadIsRejected() throws Exception {
        String token = jwtProvider.createAccessToken(new AuthUser(1L, UserType.MEMBER));
        String[] parts = token.split("\\.");   // [헤더, 내용, 서명]

        long now = clock.instant().getEpochSecond();
        String adminPayload = "{\"sub\":\"1\",\"type\":\"ADMIN\",\"iat\":%d,\"exp\":%d}".formatted(now, now + 1800);
        String encodedPayload = base64Url(adminPayload.getBytes(StandardCharsets.UTF_8));

        // 공격: 내용만 바꾸고 원래 서명을 그대로 붙임
        String tampered = parts[0] + "." + encodedPayload + "." + parts[2];

        // 대조군: 같은 내용에 우리 비밀키로 "올바른" 서명을 새로 계산해 붙임
        String signedInput = parts[0] + "." + encodedPayload;
        String validlySigned = signedInput + "." + base64Url(hmacSha256(signedInput));

        // 대조군이 통과해야, 위 공격이 "서명 때문에" 막혔다는 게 증명된다.
        // (대조군까지 막히면 JSON이 잘못 만들어진 것이라 이 테스트는 아무것도 증명하지 못함)
        assertThat(jwtProvider.parse(validlySigned)).contains(new AuthUser(1L, UserType.ADMIN));
        assertThat(jwtProvider.parse(tampered)).isEmpty();
    }

    /** JWT 서명 계산: HMAC-SHA256(헤더.내용, 비밀키). jjwt가 안에서 하는 일을 직접 해 본다. */
    private static byte[] hmacSha256(String input) throws Exception {
        javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
        mac.init(testKey());
        return mac.doFinal(input.getBytes(StandardCharsets.US_ASCII));
    }

    /** JWT는 Base64 중에서도 URL에 안전한 문자(+ 대신 -, / 대신 _)를 쓰고, 끝의 = 를 붙이지 않는다. */
    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Test
    @DisplayName("[보안] 서명이 없는 토큰(alg: none)은 거부한다")
    void unsignedTokenIsRejected() {
        // 서명 없이 만든 토큰. 옛날 JWT 라이브러리 일부는 이걸 통과시키는 취약점이 있었다.
        String unsigned = Jwts.builder()
                .subject("1")
                .claim("type", "ADMIN")
                .expiration(Date.from(clock.instant().plusSeconds(1800)))
                .compact();

        assertThat(jwtProvider.parse(unsigned)).isEmpty();
    }

    @Test
    @DisplayName("[보안] 만료 시각(exp)이 없는 토큰은 우리 키로 서명됐어도 거부한다")
    void tokenWithoutExpirationIsRejected() {
        String noExp = Jwts.builder()
                .subject("1")
                .claim("type", "MEMBER")
                .signWith(testKey(), Jwts.SIG.HS256)
                .compact();

        assertThat(jwtProvider.parse(noExp)).isEmpty();
    }

    @Test
    @DisplayName("[보안] type이 MEMBER·ADMIN이 아니면 거부한다")
    void unknownTypeIsRejected() {
        String unknownType = Jwts.builder()
                .subject("1")
                .claim("type", "SUPER_ADMIN")
                .expiration(Date.from(clock.instant().plusSeconds(1800)))
                .signWith(testKey(), Jwts.SIG.HS256)
                .compact();

        assertThat(jwtProvider.parse(unknownType)).isEmpty();
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"")
    @NullAndEmptySource                      // null과 "" 두 경우
    @ValueSource(strings = {" ", "abc", "a.b.c"})
    @DisplayName("[보안] 비어 있거나 JWT 모양이 아니면 예외 없이 빈 값을 돌려준다")
    void malformedTokenIsRejected(String token) {
        assertThat(jwtProvider.parse(token)).isEmpty();
    }

    /** 테스트에서 직접 토큰을 만들 때 쓰는, JwtProvider와 같은 키. */
    private static SecretKey testKey() {
        return Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }
}