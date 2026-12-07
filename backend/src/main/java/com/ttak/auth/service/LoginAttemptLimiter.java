package com.ttak.auth.service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.security.AuthLimitProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 로그인 시도 제한: 아이디 + IP로 5번 연속 실패하면 15분 잠금 (S-02, NFR-SEC-10, api.md 4.1).
 *
 * [기억하는 방법: Caffeine 캐시]
 * "아이디|IP" → 실패 횟수를 서버 메모리에 기억한다. 서버가 1대라 DB나 Redis 없이 메모리로 충분하다 (tech-stack.md 4장).
 * - expireAfterWrite(15분): 마지막으로 값을 쓴(= 마지막으로 실패한) 뒤 15분이 지나면 기록이 저절로 사라진다.
 *   그래서 잠금도 "마지막 실패부터 15분"이 된다. 잠긴 동안의 시도는 비밀번호를 보지 않고 거절하고 실패로 세지 않아서,
 *   잠금이 계속 연장되지는 않는다.
 * - maximumSize(10만): 기억하는 개수의 상한. 아이디를 무작위로 바꿔 가며 보내는 공격에도 메모리가 끝없이 늘지 않는다.
 *   상한을 넘으면 Caffeine이 오래 안 쓴 것부터 지운다 (한계는 tech-stack.md 2.4).
 *
 * [시계]
 * Caffeine은 원래 컴퓨터 시계로 15분을 잰다. 우리 Clock을 쓰게 바꿔야(ticker) 테스트에서 15분 뒤를 바로 만들 수 있다.
 *
 * [서버를 재시작하면 기록이 사라진다] api.md 4.1에서 받아들인 한계.
 */
@Component
public class LoginAttemptLimiter {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptLimiter.class);

    private final Cache<String, Integer> failures;
    private final int maxFailures;

    public LoginAttemptLimiter(AuthLimitProperties properties, Clock clock) {
        this.maxFailures = properties.loginMaxFailures();
        this.failures = Caffeine.newBuilder()
                .expireAfterWrite(properties.loginLockDuration())
                .maximumSize(properties.maxTrackedKeys())
                // Ticker: Caffeine이 "지금"을 나노초로 묻는 인터페이스. 우리 Clock의 밀리초를 나노초로 바꿔 돌려준다.
                .ticker(() -> TimeUnit.MILLISECONDS.toNanos(clock.millis()))
                .build();
    }

    /**
     * 잠겨 있으면 TOO_MANY_LOGIN_ATTEMPTS. 비밀번호를 확인하기 "전에" 부른다.
     * 그래야 잠긴 동안에는 DB 조회도, 비싼 BCrypt도 하지 않는다 (공격으로 CPU를 쓰지 못하게).
     */
    public void checkNotLocked(String loginId, String clientIp) {
        Integer count = failures.getIfPresent(key(loginId, clientIp));
        if (count != null && count >= maxFailures) {
            throw new BusinessException(ErrorCode.TOO_MANY_LOGIN_ATTEMPTS);
        }
    }

    /**
     * 실패를 하나 센다. 없는 아이디도 똑같이 센다.
     * 다르게 세면(없는 아이디는 안 잠김) "잠기는 아이디 = 있는 아이디"가 되어 아이디 목록이 드러난다 (api.md 4.1).
     */
    public void recordFailure(String loginId, String clientIp) {
        // asMap().merge: 없으면 1을 넣고, 있으면 기존 값 + 1. 같은 키에 동시에 와도 한 번씩 정확히 더해진다.
        int count = failures.asMap().merge(key(loginId, clientIp), 1, Integer::sum);
        if (count == maxFailures) {
            // 정확히 잠기는 순간에만 한 번 남긴다 (잠긴 뒤의 시도마다 남기면 로그가 쏟아짐).
            // 아이디는 남기지 않는다 (conventions.md 8장). IP는 공격 출처를 보려고 남긴다.
            log.warn("로그인 시도 제한으로 잠금: ip={}", clientIp);
        }
    }

    /** 성공하면 그 아이디+IP의 실패 기록을 지운다 (api.md 4.1). */
    public void recordSuccess(String loginId, String clientIp) {
        failures.invalidate(key(loginId, clientIp));
    }

    /**
     * 기억하는 키. 아이디는 소문자로 바꾼다.
     * DB는 대소문자를 구분하지 않아서(utf8mb4_0900_ai_ci) "TestUser"와 "testuser"는 같은 계정이다.
     * 구분해서 세면 대소문자를 바꿔 가며 5번씩 더 시도할 수 있다.
     * Locale.ROOT: 실행 환경의 언어 설정과 상관없이 같은 규칙으로 바꾼다 (터키어 설정에서는 "I".toLowerCase()가 다른 글자가 됨).
     */
    private static String key(String loginId, String clientIp) {
        return loginId.toLowerCase(Locale.ROOT) + "|" + clientIp;
    }
}