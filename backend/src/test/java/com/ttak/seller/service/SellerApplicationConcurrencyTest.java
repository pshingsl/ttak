package com.ttak.seller.service;

import com.ttak.IntegrationTest;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.service.SignupService;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.seller.dto.SellerApplicationRequest;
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
 * 같은 회원이 동시에 10번 처음 신청하면 판매자 행과 현재 계좌가 하나씩만 남는지.
 * 방식과 @Transactional이 없는 이유는 SignupConcurrencyTest 주석과 같다.
 * 실패한 9개의 트랜잭션이 진짜로 롤백되어 계좌가 남지 않는지도 여기서 확인한다 (컨트롤러 테스트는 못 함).
 */
@IntegrationTest
class SellerApplicationConcurrencyTest {

    private static final String LOGIN_ID = "sellerrace01";
    private static final int THREADS = 10;

    @Autowired private SellerApplicationService sellerApplicationService;
    @Autowired private SignupService signupService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        // 외래 키 순서대로 지운다: 계좌 → 판매자 → 회원
        jdbcTemplate.update("""
                DELETE a FROM seller_account a JOIN seller s ON s.seller_id = a.seller_id
                JOIN member m ON m.member_id = s.member_id WHERE m.login_id = ?
                """, LOGIN_ID);
        jdbcTemplate.update("DELETE s FROM seller s JOIN member m ON m.member_id = s.member_id WHERE m.login_id = ?",
                LOGIN_ID);
        jdbcTemplate.update("DELETE FROM member WHERE login_id = ?", LOGIN_ID);
    }

    @Test
    @DisplayName("[API 4.3] 같은 회원이 동시에 10번 신청하면 1번만 성공하고, 판매자와 현재 계좌는 하나씩만 남는다")
    void onlyOneApplicationSurvives() throws Exception {
        long memberId = signupService.signup(new SignupRequest(LOGIN_ID, "Test1234!", "동시신청")).memberId();
        SellerApplicationRequest request = new SellerApplicationRequest("5555555555", "동시공방",
                new SellerApplicationRequest.AccountRequest("004", "0000000000123", "홍길동"));

        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Throwable>> results = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            results.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    sellerApplicationService.apply(memberId, request);
                    return null;
                } catch (Throwable e) {
                    return e;
                }
            }));
        }
        ready.await();
        start.countDown();

        List<Throwable> outcomes = new ArrayList<>();
        for (Future<Throwable> result : results) {
            outcomes.add(result.get(30, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(outcomes.stream().filter(Objects::isNull).count()).isEqualTo(1);
        assertThat(outcomes.stream().filter(Objects::nonNull))
                .hasSize(THREADS - 1)
                .allSatisfy(e -> assertThat(isAlreadyApplied(e)).as("실패 원인: %s", e).isTrue());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM seller WHERE member_id = ?", Integer.class, memberId)).isEqualTo(1);
        // 실패한 9개가 계좌를 남기지 않았다 = 트랜잭션이 진짜로 롤백됐다
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM seller_account a JOIN seller s ON s.seller_id = a.seller_id WHERE s.member_id = ?
                """, Integer.class, memberId)).isEqualTo(1);
    }

    /** 먼저 조회에서 걸리면 BusinessException, 조회를 통과했는데 INSERT에서 걸리면 DuplicateKeyException */
    private static boolean isAlreadyApplied(Throwable e) {
        if (e instanceof BusinessException businessException) {
            return businessException.getErrorCode() == ErrorCode.SELLER_ALREADY_APPLIED;
        }
        return e instanceof DuplicateKeyException && e.getMessage().contains("uk_seller_member");
    }
}