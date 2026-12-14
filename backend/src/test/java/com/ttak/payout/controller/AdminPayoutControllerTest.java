package com.ttak.payout.controller;

import com.ttak.IntegrationTest;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.settlement.SettlementTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 관리자 지급 API (FR-PAY-01~03, api.md 4.16, UI-A-06). 목록 조건, 상세의 계좌(가린 값)·시도 이력.
 *
 * [다른 테스트의 지급이 섞이는 문제] 전체 목록은 DB의 모든 지급을 본다. 커밋 모드 테스트(PayoutJobTest 등)가
 * 지우지 못한 지급이 있어도 흔들리지 않게, 전체 목록은 이 테스트만 쓰는 지급일(2025년 3월)로 거른다.
 */
@IntegrationTest
@Transactional
class AdminPayoutControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private AdminMapper adminMapper;
    @Autowired private TestClock clock;

    private MockMvc mockMvc;
    private SettlementTestData settlements;
    private long sellerA;
    private long sellerB;
    private long adminId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset("2026-12-15T10:00:00");
        OrderTestData data = new OrderTestData(jdbcTemplate);
        long buyerId = data.member("payadmbuyer01");
        sellerA = data.seller("payadmseller01", "9696969601");
        sellerB = data.seller("payadmseller02", "9696969602");
        settlements = new SettlementTestData(jdbcTemplate, data, buyerId);

        Admin admin = Admin.create("payadmin01", "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "지급관리자", LocalDateTime.of(2026, 12, 7, 10, 0));
        adminMapper.insert(admin);
        adminId = admin.getAdminId();
    }

    @Test
    @DisplayName("[4.16] 지급일이 늦은 것부터, 같으면 지급 ID 큰 것부터. 판매자 ID·상호가 붙는다. to와 같은 지급일은 빠진다")
    void listAll() throws Exception {
        long aOld = payoutOf(settlements.confirmedSettlement(sellerA, "2025-03-03 00:00:00", "2025-03-10 00:00:00",
                10_000, "2025-03-12"));
        long aNew = payoutOf(settlements.confirmedSettlement(sellerA, "2025-03-10 00:00:00", "2025-03-17 00:00:00",
                20_000, "2025-03-19"));
        long bNew = payoutOf(settlements.confirmedSettlement(sellerB, "2025-03-10 00:00:00", "2025-03-17 00:00:00",
                10_000, "2025-03-19"));
        settlements.confirmedSettlement(sellerA, "2025-03-17 00:00:00", "2025-03-24 00:00:00", 10_000, "2025-03-26");

        asAdmin("/api/admin/payouts", "from", "2025-03-01", "to", "2025-03-26")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.content[0].payoutId").value(bNew))
                .andExpect(jsonPath("$.data.content[0].sellerId").value(sellerB))
                .andExpect(jsonPath("$.data.content[0].businessName").value("주문공방"))
                .andExpect(jsonPath("$.data.content[1].payoutId").value(aNew))
                .andExpect(jsonPath("$.data.content[1].amount").value(17_600))
                .andExpect(jsonPath("$.data.content[1].payoutDate").value("2025-03-19"))
                .andExpect(jsonPath("$.data.content[1].status").value("READY"))
                .andExpect(jsonPath("$.data.content[1].paidAt").value(nullValue()))
                .andExpect(jsonPath("$.data.content[2].payoutId").value(aOld));
    }

    @Test
    @DisplayName("[4.16] sellerId로 한 판매자만, status로 상태만 (관리자 확인 대기만 모아 보기)")
    void filterBySellerAndStatus() throws Exception {
        payoutOf(settlements.confirmedSettlement(sellerA, "2025-03-03 00:00:00", "2025-03-10 00:00:00",
                10_000, "2025-03-12"));
        long aWaiting = payoutOf(settlements.confirmedSettlement(sellerA, "2025-03-10 00:00:00", "2025-03-17 00:00:00",
                10_000, "2025-03-19"));
        long bWaiting = payoutOf(settlements.confirmedSettlement(sellerB, "2025-03-10 00:00:00", "2025-03-17 00:00:00",
                10_000, "2025-03-19"));
        jdbcTemplate.update("UPDATE payout SET status = 'WAITING_ADMIN' WHERE payout_id IN (?, ?)", aWaiting, bWaiting);

        asAdmin("/api/admin/payouts", "sellerId", String.valueOf(sellerA))
                .andExpect(jsonPath("$.data.totalElements").value(2));
        asAdmin("/api/admin/payouts", "sellerId", String.valueOf(sellerA), "status", "WAITING_ADMIN")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].payoutId").value(aWaiting));
    }

    @Test
    @DisplayName("[4.16, POL-37, 12-5 결정] 상세: 보낸 계좌는 은행 코드·가린 번호·예금주, 시도 이력은 번호 순서. 암호문 칸은 없다")
    void detail() throws Exception {
        long payoutId = payoutOf(settlements.confirmedSettlement(sellerB, "2025-03-10 00:00:00", "2025-03-17 00:00:00",
                10_000, "2025-03-19"));
        attempt(payoutId, 1, "DEFERRED", "MAINTENANCE", null, "2025-03-19 10:00:01");
        attempt(payoutId, 2, "SUCCEEDED", null, "MB-test-0001", "2025-03-19 10:30:01");
        jdbcTemplate.update("UPDATE payout SET status = 'PAID', paid_at = '2025-03-19 10:30:02' WHERE payout_id = ?",
                payoutId);

        asAdmin("/api/admin/payouts/" + payoutId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.payoutId").value(payoutId))
                .andExpect(jsonPath("$.data.sellerId").value(sellerB))
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paidAt").value("2025-03-19T10:30:02"))
                .andExpect(jsonPath("$.data.bankCode").value("004"))
                .andExpect(jsonPath("$.data.accountNumberMasked").value("000-***-***123"))
                .andExpect(jsonPath("$.data.accountHolder").value("테스트예금주"))
                .andExpect(jsonPath("$.data.accountNumberEnc").doesNotExist())
                .andExpect(jsonPath("$.data.accountNumber").doesNotExist())
                .andExpect(jsonPath("$.data.attempts.length()").value(2))
                .andExpect(jsonPath("$.data.attempts[0].attemptNo").value(1))
                .andExpect(jsonPath("$.data.attempts[0].idempotencyKey").value(payoutId + "-1"))
                .andExpect(jsonPath("$.data.attempts[0].status").value("DEFERRED"))
                .andExpect(jsonPath("$.data.attempts[0].bankResponseCode").value("MAINTENANCE"))
                .andExpect(jsonPath("$.data.attempts[0].bankTransactionId").value(nullValue()))
                .andExpect(jsonPath("$.data.attempts[1].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data.attempts[1].bankTransactionId").value("MB-test-0001"))
                .andExpect(jsonPath("$.data.attempts[1].respondedAt").value("2025-03-19T10:30:01"));
    }

    @Test
    @DisplayName("[V12, 12-5] 가린 값이 없는 정산(V12 전 2차 확정)의 지급은 가린 번호가 null, 시도가 없으면 빈 목록. 없는 지급은 404")
    void detailWithoutMaskedAndNotFound() throws Exception {
        long settlementId = settlements.confirmedSettlement(sellerA, "2025-03-10 00:00:00", "2025-03-17 00:00:00",
                10_000, "2025-03-19");
        jdbcTemplate.update("UPDATE settlement SET account_number_masked = NULL WHERE settlement_id = ?", settlementId);

        asAdmin("/api/admin/payouts/" + payoutOf(settlementId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bankCode").value("004"))
                .andExpect(jsonPath("$.data.accountNumberMasked").value(nullValue()))
                .andExpect(jsonPath("$.data.attempts.length()").value(0));
        asAdmin("/api/admin/payouts/999999999")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PAYOUT_NOT_FOUND"));
    }

    @Test
    @DisplayName("[4.16] from만 있거나 모르는 상태 값이면 400")
    void badParameters() throws Exception {
        asAdmin("/api/admin/payouts", "from", "2025-03-01")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        asAdmin("/api/admin/payouts", "status", "DONE")
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("[권한] 회원(판매자 포함) 토큰은 403")
    void requiresAdmin() throws Exception {
        long sellerMemberId = jdbcTemplate.queryForObject("SELECT member_id FROM seller WHERE seller_id = ?",
                Long.class, sellerA);
        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/payouts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(
                                new AuthUser(sellerMemberId, UserType.MEMBER))))
                .andExpect(status().isForbidden());
    }

    // =================================================================

    private long payoutOf(long settlementId) {
        return jdbcTemplate.queryForObject("SELECT payout_id FROM payout WHERE settlement_id = ?", Long.class, settlementId);
    }

    /** 결과가 정해진 시도 (ck_payout_attempt_result: 성공은 거래 ID, 실패·점검 중은 응답 코드) */
    private void attempt(long payoutId, int attemptNo, String status, String responseCode, String transactionId,
                         String at) {
        jdbcTemplate.update("""
                INSERT INTO payout_attempt (payout_id, attempt_no, idempotency_key, status, bank_response_code,
                    bank_transaction_id, requested_at, responded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
                payoutId, attemptNo, payoutId + "-" + attemptNo, status, responseCode, transactionId, at, at);
    }

    private ResultActions asAdmin(String url, String... params) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.get(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(
                        new AuthUser(adminId, UserType.ADMIN)));
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }
}