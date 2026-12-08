package com.ttak.common.security;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.time.TestClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * IP별 요청 수 제한 (S-02). 앱을 띄우지 않고 필터만 직접 실행한다.
 *
 * MockHttpServletRequest/Response: 진짜 서버 없이 요청·응답을 흉내 내는 Spring 테스트 도구.
 * MockFilterChain: "다음 필터"를 흉내 낸다. 필터가 요청을 통과시켰으면 getRequest()에 그 요청이 남는다.
 *
 * 응답 형식(JSON)을 만드는 GlobalExceptionHandler 대신, 넘겨받은 예외를 기록만 하는 가짜 처리기를 넣는다.
 * BusinessException → 429 JSON 변환은 GlobalExceptionHandlerTest가 이미 확인한다.
 */
class AuthRateLimitFilterTest {

    private static final String IP = "203.0.113.10";

    private final TestClock clock = TestClock.at("2026-12-08T10:00:00");
    private final List<Exception> resolved = new ArrayList<>();
    private final AuthRateLimitFilter filter = new AuthRateLimitFilter(
            new AuthLimitProperties(5, Duration.ofMinutes(15), 20, 100_000),
            clock,
            (request, response, handler, ex) -> {   // 가짜 예외 처리기: 받은 예외만 기록
                resolved.add(ex);
                return null;
            });

    @Test
    @DisplayName("[S-02] 같은 IP에서 인증 API 20번까지는 통과한다")
    void twentyRequestsPass() throws Exception {
        for (int i = 0; i < 20; i++) {
            assertThat(send("/api/auth/login", IP).passed()).isTrue();
        }
    }

    @Test
    @DisplayName("[S-02] 21번째는 막히고, TOO_MANY_REQUESTS와 Retry-After 헤더가 나간다")
    void twentyFirstRequestIsBlocked() throws Exception {
        sendTimes("/api/auth/login", IP, 20);

        Result result = send("/api/auth/login", IP);

        assertThat(result.passed()).isFalse();
        assertThat(result.response().getHeader("Retry-After")).isNotNull();
        assertThat(resolved).singleElement()
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.TOO_MANY_REQUESTS));
    }

    @Test
    @DisplayName("[S-02] 다른 IP는 따로 센다")
    void otherIpHasOwnLimit() throws Exception {
        sendTimes("/api/auth/login", IP, 20);

        assertThat(send("/api/auth/login", "203.0.113.20").passed()).isTrue();
    }

    @Test
    @DisplayName("[S-02] 회원가입, 아이디 확인, 카카오 로그인 시작도 같은 통에서 센다 (아이디를 바꿔 가며 피할 수 없게)")
    void allAuthApisShareOneLimit() throws Exception {
        sendTimes("/api/auth/signup", IP, 10);
        sendTimes("/api/auth/login-ids/someone01/exists", IP, 5);
        sendTimes("/oauth2/authorization/kakao", IP, 5);

        assertThat(send("/api/auth/login", IP).passed()).isFalse();
    }

    @Test
    @DisplayName("[S-02] 인증 API가 아니면 제한하지 않는다 (상품 목록 등)")
    void nonAuthApiIsNotLimited() throws Exception {
        for (int i = 0; i < 30; i++) {
            assertThat(send("/api/products", IP).passed()).isTrue();
        }
    }

    @Test
    @DisplayName("[S-02] 다 쓴 뒤 1분이 지나면 다시 20번을 쓸 수 있다 (몰아쓰기 없이 조금씩 참)")
    void refillsAfterOneMinute() throws Exception {
        sendTimes("/api/auth/login", IP, 20);

        clock.advance(Duration.ofMinutes(1));

        for (int i = 0; i < 20; i++) {
            assertThat(send("/api/auth/login", IP).passed()).isTrue();
        }
    }

    @Test
    @DisplayName("[7-3 약점 1] 판매자 신청 POST도 인증 API와 같은 IP 통을 쓴다")
    void sellerApplicationPostIsLimited() throws Exception {
        sendTimes("/api/auth/login", IP, 20);

        assertThat(send("/api/seller-applications", IP).passed()).isFalse();
    }

    @Test
    @DisplayName("[7-3 약점 1] 내 신청 상태 조회(GET)는 제한하지 않는다")
    void sellerApplicationGetIsNotLimited() throws Exception {
        sendTimes("/api/auth/login", IP, 20);

        assertThat(sendGet("/api/seller-applications/me", IP).passed()).isTrue();
    }

    private Result sendGet(String uri, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return new Result(chain.getRequest() != null, response);
    }

    // ---------------------------------------------------------------

    private record Result(boolean passed, MockHttpServletResponse response) {
    }

    private Result send(String uri, String ip) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", uri);
        request.setRemoteAddr(ip);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        // 다음 필터로 넘어갔으면 chain에 요청이 기록된다
        return new Result(chain.getRequest() != null, response);
    }

    private void sendTimes(String uri, String ip, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            send(uri, ip);
        }
    }
}