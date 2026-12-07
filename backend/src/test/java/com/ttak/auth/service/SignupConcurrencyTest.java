package com.ttak.auth.service;

import com.ttak.IntegrationTest;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 같은 아이디로 동시에 가입하면 한 명만 성공하는지 (이슈 #6 "반드시 테스트").
 *
 * [왜 따로 뺐나]
 * 여러 스레드가 각자 트랜잭션을 커밋해야 진짜 동시 상황이 된다. 그래서 @Transactional(롤백)을 쓸 수 없고,
 * 테스트가 끝나면 @AfterEach에서 직접 지운다. 안 지우면 같은 DB를 쓰는 다른 테스트(회원 수를 세는 AuthTablesTest 등)가 깨진다.
 *
 * [어떻게 "동시에" 만드나]
 * 스레드 10개를 만들고, 모두 출발선(start)에서 기다리게 한 뒤 한 번에 출발시킨다.
 * 그냥 차례로 실행하면 첫 번째가 끝난 뒤 두 번째가 시작돼서, 중복 확인(existsByLoginId)에서 다 걸러져 버린다.
 * 그러면 "DB 유니크 제약이 마지막 방어선"이라는 걸 확인하지 못한다.
 *
 * [이 테스트가 확인하지 못하는 것]
 * 스레드가 실제로 겹칠지는 운영체제가 정해서, 매번 같은 길(빠른 확인 / DB 제약)로 막힌다는 보장이 없다.
 * 각 길이 맞게 동작하는지는 SignupServiceTest(Mockito)와 GlobalExceptionHandlerTest가 항상 같은 방식으로 확인한다.
 * 이 테스트는 "실제 DB에서 동시에 가입해도 한 명만 남는다"는 결과만 확인한다.
 */
@IntegrationTest
class SignupConcurrencyTest {

    private static final String LOGIN_ID = "racetest01";
    private static final int THREADS = 10;

    @Autowired
    private SignupService signupService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM member WHERE login_id = ?", LOGIN_ID);
    }

    @Test
    @DisplayName("[FR-AUTH-06] 같은 아이디로 10명이 동시에 가입하면 1명만 성공하고 9명은 중복으로 실패한다")
    void onlyOneSucceedsWhenSignupsRace() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch ready = new CountDownLatch(THREADS);   // 10개가 모두 출발선에 왔는지
        CountDownLatch start = new CountDownLatch(1);         // 출발 신호

        List<Future<Throwable>> results = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            // 각 스레드: 출발선에 도착 → 신호를 기다림 → 가입 시도 → 성공이면 null, 실패면 예외를 돌려줌
            results.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    signupService.signup(new SignupRequest(LOGIN_ID, "Test1234!", "동시가입"));
                    return null;
                } catch (Throwable e) {
                    return e;
                }
            }));
        }

        ready.await();       // 10개 모두 출발선에 올 때까지 기다린 뒤
        start.countDown();   // 한 번에 출발

        List<Throwable> outcomes = new ArrayList<>();
        for (Future<Throwable> result : results) {
            outcomes.add(result.get(30, TimeUnit.SECONDS));   // 30초 안에 안 끝나면 테스트 실패 (무한 대기 방지)
        }
        pool.shutdown();

        long successCount = outcomes.stream().filter(Objects::isNull).count();
        List<Throwable> failures = outcomes.stream().filter(Objects::nonNull).toList();

        assertThat(successCount).isEqualTo(1);
        // 실패는 모두 "중복" 때문이어야 한다. 다른 이유(데드락, 연결 부족 등)로 실패했으면 그건 버그다.
        // 먼저 확인에서 걸리면 BusinessException, 확인을 통과했는데 DB에서 걸리면 DuplicateKeyException이다.
        assertThat(failures).hasSize(THREADS - 1).allSatisfy(e -> assertThat(isDuplicate(e)).isTrue());
        // DB에도 정확히 한 명만 있어야 한다
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM member WHERE login_id = ?", Integer.class, LOGIN_ID)).isEqualTo(1);
    }

    private static boolean isDuplicate(Throwable e) {
        if (e instanceof BusinessException businessException) {
            return businessException.getErrorCode() == ErrorCode.LOGIN_ID_DUPLICATED;
        }
        return e instanceof DuplicateKeyException && e.getMessage().contains("uk_member_login_id");
    }
}