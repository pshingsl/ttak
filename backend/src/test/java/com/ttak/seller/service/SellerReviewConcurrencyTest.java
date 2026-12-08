package com.ttak.seller.service;

import com.ttak.IntegrationTest;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.service.SignupService;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.seller.dto.SellerApplicationRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 관리자 여러 명이 같은 신청을 동시에 승인·반려하면 하나만 성공하고, 작업 기록도 하나만 남는지.
 * @Transactional이 없어서 각 요청이 진짜로 커밋·롤백된다 (7-3 약점 2: 커밋 방식 테스트).
 * 결과가 "기록 1개, 그 기록의 작업 = 판매자의 최종 상태"면, 상태 변경과 기록이 한 묶음으로 움직인 것이다.
 */
@IntegrationTest
class SellerReviewConcurrencyTest {

    private static final String MEMBER_LOGIN_ID = "reviewrace01";
    private static final String ADMIN_LOGIN_ID = "reviewraceadmin01";
    private static final int THREADS = 10;

    @Autowired private SellerReviewService sellerReviewService;
    @Autowired private SellerApplicationService sellerApplicationService;
    @Autowired private SignupService signupService;
    @Autowired private AdminMapper adminMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        // 외래 키 순서: 작업 기록 → 계좌 → 판매자 → 회원, 관리자
        jdbcTemplate.update("DELETE l FROM admin_audit_log l JOIN admin a ON a.admin_id = l.admin_id WHERE a.login_id = ?",
                ADMIN_LOGIN_ID);
        jdbcTemplate.update("""
                DELETE sa FROM seller_account sa JOIN seller s ON s.seller_id = sa.seller_id
                JOIN member m ON m.member_id = s.member_id WHERE m.login_id = ?
                """, MEMBER_LOGIN_ID);
        jdbcTemplate.update("DELETE s FROM seller s JOIN member m ON m.member_id = s.member_id WHERE m.login_id = ?",
                MEMBER_LOGIN_ID);
        jdbcTemplate.update("DELETE FROM member WHERE login_id = ?", MEMBER_LOGIN_ID);
        jdbcTemplate.update("DELETE FROM admin WHERE login_id = ?", ADMIN_LOGIN_ID);
    }

    @Test
    @DisplayName("[T-71, T-72] 승인 5번·반려 5번을 동시에 하면 1번만 성공하고, 기록도 1개이며 최종 상태와 맞다")
    void onlyOneReviewWins() throws Exception {
        Admin admin = Admin.create(ADMIN_LOGIN_ID, "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "동시관리자", LocalDateTime.of(2026, 12, 8, 10, 0));
        adminMapper.insert(admin);
        long memberId = signupService.signup(new SignupRequest(MEMBER_LOGIN_ID, "Test1234!", "동시검토")).memberId();
        long sellerId = sellerApplicationService.apply(memberId, new SellerApplicationRequest("7777777777", "동시공방",
                new SellerApplicationRequest.AccountRequest("004", "0000000000123", "홍길동"))).sellerId();

        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Throwable>> results = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            boolean approve = i % 2 == 0;   // 짝수는 승인, 홀수는 반려
            Callable<Throwable> task = () -> {
                ready.countDown();
                start.await();
                try {
                    if (approve) {
                        sellerReviewService.approve(admin.getAdminId(), sellerId);
                    } else {
                        sellerReviewService.reject(admin.getAdminId(), sellerId, "동시 반려");
                    }
                    return null;
                } catch (Throwable e) {
                    return e;
                }
            };
            results.add(pool.submit(task));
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
                .allSatisfy(e -> assertThat(e)
                        .isInstanceOf(BusinessException.class)
                        .extracting("errorCode").isEqualTo(ErrorCode.SELLER_NOT_PENDING));

        // 기록은 정확히 1개이고, 그 기록의 작업이 판매자의 최종 상태와 맞아야 한다
        String finalStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM seller WHERE seller_id = ?", String.class, sellerId);
        List<String> actions = jdbcTemplate.queryForList(
                "SELECT action_type FROM admin_audit_log WHERE target_type = 'SELLER' AND target_id = ?",
                String.class, sellerId);
        assertThat(actions).hasSize(1);
        assertThat(actions.get(0)).isEqualTo("APPROVED".equals(finalStatus) ? "SELLER_APPROVE" : "SELLER_REJECT");
    }
}