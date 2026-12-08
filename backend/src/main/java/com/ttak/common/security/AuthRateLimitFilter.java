package com.ttak.common.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.TimeMeter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * 인증 API의 IP별 요청 수 제한: 1분에 20번 (S-02, NFR-SEC-10, api.md 4.1).
 *
 * [대상]
 * /api/auth/** 전부(로그인, 회원가입, 아이디 확인, 재발급, 로그아웃, 관리자 로그인)와 카카오 로그인 시작 /oauth2/authorization/**.
 * 로그인 시도 제한(아이디+IP)은 아이디를 바꿔 가며 시도하면 피할 수 있어서, IP 하나가 보낼 수 있는 양 자체를 제한한다.
 * 회원가입은 요청마다 BCrypt(0.1초)를 해서, 대량으로 보내면 CPU를 다 쓴다 (6-3b 검토).
 * 카카오 로그인 시작은 요청마다 세션을 만든다 (ADR 0002).
 *
 * [토큰 버킷: Bucket4j] (tech-stack.md 2.4)
 * IP마다 20개짜리 통을 하나 둔다. 요청마다 하나씩 꺼내 쓰고, 통은 1분에 20개(3초에 1개꼴)씩 다시 찬다.
 * 비어 있으면 429. "1분에 20번"을 고정된 1분 단위로 세면 10:00:59에 20번, 10:01:00에 20번 → 2초에 40번이 통과한다.
 * 토큰 버킷은 그런 몰아치기가 안 된다.
 *
 * [통 보관: Caffeine]
 * IP → 통. 1분 넘게 안 쓴 통은 지운다(그때쯤이면 가득 차 있어서 지워도 같다). 개수 상한도 둔다.
 *
 * [@Component가 아닌 이유] JwtAuthenticationFilter와 같다 (두 번 실행 방지). SecurityConfig에서 new로 만든다.
 *
 * [순서] JWT 필터보다 앞에 둔다. 막을 요청이면 토큰 검사(서명 계산)도 하지 않고 바로 돌려보낸다.
 * 그리고 판매자 신청 POST /api/seller-applications (선점 반복 방지, 7-3 약점 1)
 */
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AuthRateLimitFilter.class);

    private static final String[] LIMITED_PREFIXES = {"/api/auth/", "/oauth2/authorization/"};

    private final Cache<String, Bucket> buckets;
    private final int requestsPerMinute;
    private final TimeMeter timeMeter;
    private final HandlerExceptionResolver exceptionResolver;

    /**
     * 인증 API 말고 요청 수를 제한하는 것: 판매자 신청 (7-3 약점 1).
     * 회원가입이 공개라서, 계정을 계속 만들며 남의 사업자번호로 신청을 반복할 수 있다(선점 반복).
     * BUSINESS_NUMBER_DUPLICATED 응답으로 "이 번호가 판매자인지" 알아내는 조회도 이걸로 속도를 늦춘다.
     * POST만 막는다. 내 신청 상태 조회(GET /me)는 화면이 자주 부를 수 있고, 위험한 작업이 아니다.
     * 인증 API와 같은 IP 통을 같이 쓴다 (통을 IP당 하나만 두는 게 단순하고, 정상 사용자는 1분에 20번을 넘지 않는다).
     */
    private static final String SELLER_APPLICATION_URI = "/api/seller-applications";

    public AuthRateLimitFilter(AuthLimitProperties properties, Clock clock, HandlerExceptionResolver exceptionResolver) {
        this.requestsPerMinute = properties.requestsPerMinute();
        this.exceptionResolver = exceptionResolver;
        this.timeMeter = timeMeterOf(clock);
        this.buckets = Caffeine.newBuilder()
                .expireAfterAccess(Duration.ofMinutes(1))
                .maximumSize(properties.maxTrackedKeys())
                .ticker(() -> TimeUnit.MILLISECONDS.toNanos(clock.millis()))
                .build();
    }

    /** true를 돌려주면 이 요청에는 필터를 실행하지 않는다. 인증 API가 아니면 건너뛴다. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        for (String prefix : LIMITED_PREFIXES) {
            if (uri.startsWith(prefix)) {
                return false;
            }
        }
        // 판매자 신청은 POST만, 경로가 정확히 같을 때만
        boolean isSellerApplication = "POST".equals(request.getMethod()) && SELLER_APPLICATION_URI.equals(uri);
        return !isSellerApplication;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String clientIp = request.getRemoteAddr();
        // get(키, 만드는 방법): 그 IP의 통이 있으면 꺼내고, 없으면 새로 만들어 넣고 꺼낸다
        Bucket bucket = buckets.get(clientIp, ip -> newBucket());

        // 하나 꺼내 보고, 결과(성공 여부, 다시 찰 때까지 남은 시간)를 받는다
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            chain.doFilter(request, response);
            return;
        }

        // Retry-After: 몇 초 뒤에 다시 시도하면 되는지 알려주는 표준 헤더 (RFC 9110). 올림해서 최소 1초.
        long waitSeconds = Math.max(1, (long) Math.ceil(probe.getNanosToWaitForRefill() / 1_000_000_000.0));
        response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(waitSeconds));
        log.info("인증 API 요청 수 제한: ip={}, {} {}", clientIp, request.getMethod(), request.getRequestURI());

        // GlobalExceptionHandler로 넘겨서 다른 오류와 같은 형식(API 1.3)으로 429를 응답한다 (SecurityConfig와 같은 방식)
        exceptionResolver.resolveException(request, response, null, new BusinessException(ErrorCode.TOO_MANY_REQUESTS));
        // chain.doFilter를 부르지 않으므로 요청은 여기서 끝난다 (컨트롤러까지 가지 않음)
    }

    private Bucket newBucket() {
        return Bucket.builder()
                // 통 크기 20, 1분에 20개를 "조금씩 계속"(greedy) 채운다 → 3초에 1개꼴
                .addLimit(Bandwidth.builder()
                        .capacity(requestsPerMinute)
                        .refillGreedy(requestsPerMinute, Duration.ofMinutes(1))
                        .build())
                // Bucket4j도 원래 컴퓨터 시계를 쓴다. 우리 Clock을 쓰게 해야 테스트에서 1분 뒤를 만들 수 있다.
                .withCustomTimePrecision(timeMeter)
                .build();
    }

    /** Bucket4j가 "지금"을 묻는 인터페이스(TimeMeter)를 우리 Clock으로 만든다. */
    private static TimeMeter timeMeterOf(Clock clock) {
        return new TimeMeter() {
            @Override
            public long currentTimeNanos() {
                return TimeUnit.MILLISECONDS.toNanos(clock.millis());
            }

            @Override
            public boolean isWallClockBased() {
                return true;   // 실제 시각(벽시계)에 기반한 시계라는 표시
            }
        };
    }
}