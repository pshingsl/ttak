package com.ttak.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * Access Token(JWT)을 만들고 검사한다 (NFR-SEC-02, api.md 1.2).
 *
 * [JWT 기초]
 * JWT는 점(.)으로 나뉜 세 부분이다:  헤더.내용.서명
 *   - 헤더: 어떤 방식으로 서명했는지         {"alg":"HS256"}
 *   - 내용: 누구인지, 언제 만료되는지        {"sub":"1","type":"MEMBER","iat":...,"exp":...}
 *   - 서명: 헤더+내용을 우리 비밀키로 계산한 값
 * 헤더와 내용은 Base64로 바꿨을 뿐이라 누구나 읽을 수 있다. 암호화가 아니다.
 * 대신 내용을 한 글자라도 바꾸면 서명이 맞지 않게 되고, 비밀키가 없으면 맞는 서명을 다시 만들 수 없다.
 * 그래서 "읽을 수는 있지만 바꿀 수는 없는" 출입증이 된다.
 *
 * [Clock을 받는 이유]
 * 만들 때(발급 시각)와 검사할 때(만료됐나?) 모두 "지금"이 필요하다.
 * Clock을 받으면 테스트에서 시계를 30분 뒤로 옮겨 만료를 바로 확인할 수 있다 (conventions.md 4장).
 *
 * [한계]
 * 토큰만 보고 DB를 보지 않아서, 탈퇴한 회원의 Access Token도 만료(최대 30분)까지는 통한다.
 * 회원 탈퇴(FR-AUTH-08, P3)를 만들 때 이 처리를 함께 정한다.
 * 판매자 권한은 토큰이 아니라 요청마다 DB로 확인하므로 이 한계와 관계없다 (A-01).
 */
@Component
public class JwtProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtProvider.class);

    /** 토큰 내용에서 회원인지 관리자인지를 담는 칸의 이름. */
    private static final String CLAIM_TYPE = "type";

    /** 서명과 검사에 쓰는 비밀키. 서버가 켜질 때 한 번만 만든다. */
    private final SecretKey key;

    private final Duration accessTokenTtl;

    private final Clock clock;

    /** 토큰 검사기. 설정이 매번 같아서 한 번 만들어 두고 계속 쓴다 (만들 때 드는 비용을 아낌). */
    private final JwtParser parser;

    public JwtProvider(JwtProperties properties, Clock clock) {
        // 문자열 비밀값을 HMAC-SHA 키 객체로 바꾼다. 32바이트보다 짧으면 jjwt도 예외를 던지지만,
        // JwtProperties에서 먼저 막아 더 알아보기 쉬운 메시지를 보여준다.
        this.key = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
        this.accessTokenTtl = properties.accessTokenTtl();
        this.clock = clock;
        this.parser = Jwts.parser()
                // 이 키로 서명된 토큰만 통과. 서명이 없거나("alg":"none") 다른 키로 서명된 토큰은 예외.
                .verifyWith(key)
                // jjwt는 원래 컴퓨터 시계로 만료를 검사한다. 우리 Clock을 쓰게 바꿔야 테스트에서 시각을 움직일 수 있다.
                // jjwt에도 Clock이라는 이름의 인터페이스(Date now())가 있어서, 람다로 우리 Clock을 감싸 넘긴다.
                .clock(() -> Date.from(clock.instant()))
                .build();
    }

    /**
     * Access Token을 만든다. 로그인 성공(6-5)과 재발급(6-4)에서 부른다.
     *
     * 만들어지는 내용 예:
     *   {"sub":"1", "type":"MEMBER", "iat":1765069200, "exp":1765071000}
     *   sub = subject(누구인지), iat = issued at(발급 시각), exp = expiration(만료 시각). 시각은 1970년부터 센 초.
     */
    public String createAccessToken(AuthUser user) {
        Instant now = clock.instant();
        return Jwts.builder()
                .subject(String.valueOf(user.id()))           // JWT 표준에서 sub는 문자열이라 숫자를 문자열로 바꾼다
                .claim(CLAIM_TYPE, user.type().name())       // "MEMBER" 또는 "ADMIN"
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(accessTokenTtl)))
                // 서명 방식을 HS256으로 못 박는다. 생략하면 jjwt가 키 길이를 보고 방식을 고르는데,
                // 나중에 비밀키 길이를 바꾸면 방식도 몰래 바뀌어 헷갈린다.
                .signWith(key, Jwts.SIG.HS256)
                .compact();                                   // 헤더.내용.서명 문자열로 합친다
    }

    /**
     * 토큰을 검사해서, 정상이면 누구인지 돌려준다. 하나라도 이상하면 빈 값(Optional.empty())을 돌려준다.
     *
     * 예외를 던지지 않고 빈 값을 돌려주는 이유:
     * 필터 입장에서는 "만료"든 "조작"이든 처리가 같다. 로그인 안 한 사람으로 보고 넘기면,
     * 로그인이 필요한 API는 SecurityConfig가 401을 내고, 공개 API는 그냥 통과한다.
     *
     * 빈 값이 되는 경우:
     *   - null이거나 빈 문자열
     *   - JWT 모양이 아님 ("abc")
     *   - 서명이 없거나("alg":"none"), 다른 키로 서명됐거나, 내용이 바뀜
     *   - 만료됨
     *   - 만료 시각(exp)이 아예 없음 → 영원히 쓸 수 있는 토큰이라 거부
     *   - sub가 숫자가 아니거나, type이 MEMBER·ADMIN이 아님
     */
    public Optional<AuthUser> parse(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            // 서명 확인과 만료 확인이 이 한 줄에서 일어난다. 실패하면 JwtException 계열 예외가 난다.
            // parseSignedClaims: "서명된" 토큰만 받는다. 서명 없는 토큰은 여기서 거부된다.
            Claims claims = parser.parseSignedClaims(token).getPayload();

            // jjwt는 exp가 "있으면" 검사하지만, 없으면 그냥 통과시킨다. 우리가 만드는 토큰에는 항상 있으니,
            // 없다면 우리가 만든 토큰이 아니라고 보고 거부한다 (방어를 한 겹 더).
            if (claims.getExpiration() == null) {
                log.warn("만료 시각이 없는 Access Token");
                return Optional.empty();
            }

            String subject = claims.getSubject();
            String type = claims.get(CLAIM_TYPE, String.class);
            if (subject == null || type == null) {
                log.warn("필수 값(sub, type)이 없는 Access Token");
                return Optional.empty();
            }

            // Long.parseLong("abc") → NumberFormatException, UserType.valueOf("SUPER") → IllegalArgumentException.
            // 둘 다 IllegalArgumentException 계열이라 아래 두 번째 catch에서 함께 잡힌다.
            return Optional.of(new AuthUser(Long.parseLong(subject), UserType.valueOf(type)));

        } catch (ExpiredJwtException e) {
            // 만료는 30분마다 누구에게나 생기는 정상적인 일이다. 로그를 남기지 않는다.
            // (남기면 배포 서버 로그의 대부분이 이 줄이 되어, 진짜 문제가 묻힌다)
            return Optional.empty();

        } catch (JwtException | IllegalArgumentException e) {
            // 서명이 틀렸거나 형식이 이상한 토큰. 정상 사용자에게는 거의 생기지 않아서, 위조 시도일 수 있다.
            // 그래서 WARN으로 남겨 배포 서버에서도 보이게 한다. 갑자기 늘어나면 누가 공격 중이라는 신호다.
            //
            // 토큰 값과 예외 메시지는 남기지 않는다 (conventions.md 10장). 예외 메시지에 토큰 내용 일부가 들어갈 수 있다.
            // 예외 "종류"만 남긴다. 예: SignatureException(서명 틀림), MalformedJwtException(모양이 이상함)
            //
            // 알고 받아들이는 점: JWT_SECRET을 바꾸면 그 순간 사용자들의 토큰이 전부 "서명 틀림"이 되어
            // 이 로그가 30분 동안 쏟아진다. 비밀키를 바꾸는 일은 거의 없어서 받아들인다.
            log.warn("서명이나 형식이 올바르지 않은 Access Token: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
    /** 로그인·재발급 응답의 expiresIn(초)에 쓴다 (api.md 4.1). */
    public Duration accessTokenTtl() {
        return accessTokenTtl;
    }
}