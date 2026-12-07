package com.ttak.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 요청마다 Authorization 헤더의 Access Token을 읽어, 정상이면 "누가 보냈는지"를 SecurityContext에 넣는다.
 *
 * [이 필터가 하지 않는 일]
 * - 요청을 막지 않는다. 토큰이 이상하면 아무것도 넣지 않고 다음으로 넘길 뿐이다.
 *   막을지 말지는 SecurityConfig의 URL 규칙이 정한다. 그래서 공개 API는 토큰이 만료됐어도 그대로 쓸 수 있다.
 *   (프론트는 항상 토큰을 붙여 보내기 때문에, 여기서 막으면 만료된 토큰을 가진 사람이 상품 목록도 못 본다)
 * - 공개 경로 목록을 따로 갖지 않는다. 목록은 SecurityConfig 한 곳에만 있다 (api.md 1.1).
 *   Bid&Buy에서 제외 경로를 필터와 설정 두 곳에서 관리하다가 로그인 직후 401이 났던 경험 때문이다.
 *
 * [@Component를 붙이지 않은 이유]
 * Spring Boot는 @Component인 Filter를 발견하면 "일반 서블릿 필터"로도 자동 등록한다.
 * 그러면 Spring Security 안에서 한 번, 밖에서 한 번 → 요청마다 두 번 실행된다.
 * 그래서 SecurityConfig에서 new로 직접 만들어 Security 안에만 넣는다.
 *
 * [OncePerRequestFilter]
 * 요청 하나에 정확히 한 번만 실행되게 해 주는 Spring의 필터 부모 클래스.
 * (오류가 나서 /error로 다시 보내지는 경우 같은 내부 이동에서 다시 실행되지 않게)
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

    /** "Bearer " 뒤에 토큰이 온다. Bearer = "이 토큰을 가진 사람". 표준 형식 (RFC 6750). */
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtProvider jwtProvider;

    public JwtAuthenticationFilter(JwtProvider jwtProvider) {
        this.jwtProvider = jwtProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (hasBearerToken(header)) {
            String token = header.substring(BEARER_PREFIX.length());

            jwtProvider.parse(token).ifPresentOrElse(
                    this::authenticate,
                    // 토큰 값은 남기지 않고, 어느 요청이었는지만 남긴다 (conventions.md 10장).
                    // DEBUG라서 로컬에서만 보인다. 위조가 의심되는 경우는 JwtProvider가 WARN으로 따로 남긴다.
                    () -> log.debug("유효하지 않은 Access Token: {} {}", request.getMethod(), request.getRequestURI()));
        }

        // 다음 필터로 넘긴다. 이 줄이 없으면 요청이 여기서 멈춰 응답이 영원히 안 간다.
        chain.doFilter(request, response);
    }

    /**
     * 헤더가 "Bearer "로 시작하는지. 대소문자는 구분하지 않는다.
     * HTTP 표준(RFC 7235)에서 인증 방식 이름("Bearer")은 대소문자를 구분하지 않기 때문이다.
     *
     * regionMatches(대소문자 무시?, 내 문자열의 시작 위치, 비교할 문자열, 그 시작 위치, 비교할 길이)
     * → header의 0번째부터 7글자가 "Bearer "와 같은지 대소문자 무시하고 비교한다.
     *   header가 7글자보다 짧으면 예외 없이 false를 돌려준다.
     */
    private boolean hasBearerToken(String header) {
        return header != null
                && header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length());
    }

    /** "이 요청은 이 사람이 보냈다"를 SecurityContext에 기록한다. */
    private void authenticate(AuthUser user) {
        // authenticated(...): "이미 확인이 끝난 사용자"라는 뜻의 인증 객체를 만든다.
        //   첫 번째 값(principal) = 누구인지 → 컨트롤러의 @AuthenticationPrincipal로 꺼낼 수 있다
        //   두 번째 값(credentials) = 비밀번호 같은 증명 수단 → 이미 확인했으니 null
        //   세 번째 값 = 권한 목록 → SecurityConfig의 hasRole()이 이걸 본다
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities());

        // 기존 SecurityContext를 고치지 않고 새로 만들어 넣는다 (Spring Security 공식 권장 방식).
        // 여러 요청이 같은 객체를 건드리는 문제를 피하기 위해서다.
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        // STATELESS라서 이 기록은 세션에 저장되지 않고, 요청이 끝나면 Spring Security가 지운다.
        // 다음 요청에서는 다시 토큰을 읽는다.
    }
}