package com.ttak.settlement.controller;

import com.ttak.IntegrationTest;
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

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 판매자 정산 API (FR-STL-10, api.md 4.12 ~ 4.14).
 * 핵심: 내 정산만 보인다(남의 정산 상세는 404), 기간은 정산 기간 시작일 기준 [from, to), 요약의 잔액은 정산 대기 항목 합계.
 *
 * 데이터는 DB에 바로 넣는다 (SettlementTestData). 토큰은 요청마다 만든다: 시계를 옮기면 미리 만든 토큰이 만료된다 (conventions.md 11장)
 */
@IntegrationTest
@Transactional
class SellerSettlementControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private TestClock clock;

    private MockMvc mockMvc;
    private SettlementTestData settlements;
    private long buyerId;
    private long sellerA;
    private long sellerB;
    private long sellerAMemberId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset("2026-12-14T10:00:00");
        OrderTestData data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("stqbuyer01");
        sellerA = data.seller("stqseller01", "9696969601");
        sellerB = data.seller("stqseller02", "9696969602");
        sellerAMemberId = data.memberIdOfSeller(sellerA);
        settlements = new SettlementTestData(jdbcTemplate, data, buyerId);
    }

    // =================================================================
    // 요약 (4.12)
    // =================================================================

    @Test
    @DisplayName("[4.12, POL-22] 잔액 = 정산 대기 항목 합계, 다음 지급일 = 가장 이른 지급 대기, 최근 정산 = 기간 시작이 가장 늦은 정산")
    void summary() throws Exception {
        long nov30 = settlements.confirmedSettlement(sellerA, "2026-11-30 00:00:00", "2026-12-07 00:00:00",
                10_000, "2026-12-09");
        settlements.confirmedSettlement(sellerA, "2026-11-23 00:00:00", "2026-11-30 00:00:00", 20_000, "2026-12-02");
        long dec7 = settlements.pendingSettlement(sellerA, "2026-12-07 00:00:00", "2026-12-14 00:00:00", 30_000);
        settlements.saleItem(sellerA, null, "2026-12-14 09:00:00", 10_000);   // 정산 대기 8,800
        settlements.saleItem(sellerA, null, "2026-12-14 09:30:00", 5_000);    // 정산 대기 4,400
        settlements.saleItem(sellerA, nov30, "2026-12-01 10:00:00", 10_000);  // 정산에 들어간 항목은 빼고 셈
        settlements.saleItem(sellerB, null, "2026-12-14 09:00:00", 50_000);   // 다른 판매자

        asSellerA("/api/seller/settlement-summary")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pendingBalance").value(13_200))
                .andExpect(jsonPath("$.data.outstandingAmount").value(0))
                .andExpect(jsonPath("$.data.nextPayoutDate").value("2026-12-02"))
                .andExpect(jsonPath("$.data.lastSettlement.settlementId").value(dec7))
                .andExpect(jsonPath("$.data.lastSettlement.periodStart").value("2026-12-07T00:00:00"))
                .andExpect(jsonPath("$.data.lastSettlement.payoutAmount").value(26_400))
                .andExpect(jsonPath("$.data.lastSettlement.status").value("PENDING"));
    }

    @Test
    @DisplayName("[4.12, #12 12-5 결정] 다음 지급일은 보내는 중(IN_PROGRESS)도 넣고, 관리자 확인 대기(WAITING_ADMIN)는 넣지 않는다")
    void nextPayoutDateIncludesInProgress() throws Exception {
        long waiting = settlements.confirmedSettlement(sellerA, "2026-11-16 00:00:00", "2026-11-23 00:00:00",
                10_000, "2026-11-25");
        long sending = settlements.confirmedSettlement(sellerA, "2026-11-23 00:00:00", "2026-11-30 00:00:00",
                10_000, "2026-12-02");
        settlements.confirmedSettlement(sellerA, "2026-11-30 00:00:00", "2026-12-07 00:00:00", 10_000, "2026-12-09");
        payoutStatus(waiting, "WAITING_ADMIN");
        payoutStatus(sending, "IN_PROGRESS");

        asSellerA("/api/seller/settlement-summary")
                .andExpect(jsonPath("$.data.nextPayoutDate").value("2026-12-02"));
    }

    @Test
    @DisplayName("[4.12] 정산도 지급 대기도 대기 항목도 없으면 0, 0, null, null")
    void emptySummary() throws Exception {
        asSellerA("/api/seller/settlement-summary")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pendingBalance").value(0))
                .andExpect(jsonPath("$.data.outstandingAmount").value(0))
                .andExpect(jsonPath("$.data.nextPayoutDate").value(nullValue()))
                .andExpect(jsonPath("$.data.lastSettlement").value(nullValue()));
    }

    // =================================================================
    // 내역 (4.13)
    // =================================================================

    @Test
    @DisplayName("[4.13] 내 정산만 기간 시작이 늦은 것부터. 금액·지급일·상태가 나온다")
    void listMine() throws Exception {
        long nov30 = settlements.confirmedSettlement(sellerA, "2026-11-30 00:00:00", "2026-12-07 00:00:00",
                100_000, "2026-12-09");
        long dec7 = settlements.pendingSettlement(sellerA, "2026-12-07 00:00:00", "2026-12-14 00:00:00", 30_000);
        settlements.pendingSettlement(sellerB, "2026-12-07 00:00:00", "2026-12-14 00:00:00", 30_000);

        asSellerA("/api/seller/settlements")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].settlementId").value(dec7))
                .andExpect(jsonPath("$.data.content[0].payoutDate").value(nullValue()))
                .andExpect(jsonPath("$.data.content[1].settlementId").value(nov30))
                .andExpect(jsonPath("$.data.content[1].periodEnd").value("2026-12-07T00:00:00"))
                .andExpect(jsonPath("$.data.content[1].totalSaleAmount").value(100_000))
                .andExpect(jsonPath("$.data.content[1].totalFeeAmount").value(12_000))
                .andExpect(jsonPath("$.data.content[1].totalFeeVatAmount").value(0))
                .andExpect(jsonPath("$.data.content[1].payoutAmount").value(88_000))
                .andExpect(jsonPath("$.data.content[1].payoutDate").value("2026-12-09"))
                .andExpect(jsonPath("$.data.content[1].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.content[1].bankCode").doesNotExist());   // 판매자 응답에 계좌 없음
    }

    @Test
    @DisplayName("[4.13, 11-3 결정] from·to는 정산 기간 시작일 기준 [from, to): to와 같은 날 시작하는 정산은 빠진다. 상태로도 거른다")
    void filterByPeriodStartAndStatus() throws Exception {
        long nov23 = settlements.confirmedSettlement(sellerA, "2026-11-23 00:00:00", "2026-11-30 00:00:00",
                10_000, "2026-12-02");
        long nov30 = settlements.pendingSettlement(sellerA, "2026-11-30 00:00:00", "2026-12-07 00:00:00", 10_000);
        settlements.pendingSettlement(sellerA, "2026-12-07 00:00:00", "2026-12-14 00:00:00", 10_000);

        asSellerA("/api/seller/settlements", "from", "2026-11-23", "to", "2026-12-07")
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].settlementId").value(nov30))
                .andExpect(jsonPath("$.data.content[1].settlementId").value(nov23));
        asSellerA("/api/seller/settlements", "from", "2026-11-23", "to", "2026-12-07", "status", "CONFIRMED")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].settlementId").value(nov23));
    }

    @Test
    @DisplayName("[4.13, 11-3 결정] 기간 한쪽만, 1년 초과, 날짜 형식 오류, 없는 상태, size 101은 400")
    void rejectsBadParameters() throws Exception {
        expectInvalid(asSellerA("/api/seller/settlements", "from", "2026-11-01"), "to");
        expectInvalid(asSellerA("/api/seller/settlements", "from", "2025-11-01", "to", "2026-11-02"), "to");
        expectInvalid(asSellerA("/api/seller/settlements", "from", "2026/11/01", "to", "2026-12-01"), "from");
        expectInvalid(asSellerA("/api/seller/settlements", "status", "DONE"), "status");
        asSellerA("/api/seller/settlements", "size", "101").andExpect(status().isBadRequest());
    }

    // =================================================================
    // 상세 (4.14)
    // =================================================================

    @Test
    @DisplayName("[4.14] 정산 정보 + 항목. 판매 항목은 주문 시점 상품명·요율, 배송비 항목은 상품명·요율이 null. 정산 기준 시각 순서")
    void detail() throws Exception {
        long settlementId = settlements.pendingSettlement(sellerA, "2026-12-07 00:00:00", "2026-12-14 00:00:00",
                33_000);
        long sale = settlements.saleItem(sellerA, settlementId, "2026-12-08 10:00:00", 30_000);
        long shipping = settlements.shippingFeeItem(sellerA, settlementId, "2026-12-09 10:00:00", 3_000);
        settlements.saleItem(sellerA, null, "2026-12-10 10:00:00", 10_000);   // 아직 정산 대기 → 상세에 없음

        asSellerA("/api/seller/settlements/" + settlementId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.settlementId").value(settlementId))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].settlementItemId").value(sale))
                .andExpect(jsonPath("$.data.items[0].itemType").value("SALE"))
                .andExpect(jsonPath("$.data.items[0].productName").value("주문 테스트 상품"))
                .andExpect(jsonPath("$.data.items[0].saleAmount").value(30_000))
                .andExpect(jsonPath("$.data.items[0].feeRateBps").value(1200))
                .andExpect(jsonPath("$.data.items[0].feeAmount").value(3_600))
                .andExpect(jsonPath("$.data.items[0].settleAmount").value(26_400))
                .andExpect(jsonPath("$.data.items[0].confirmedAt").value("2026-12-08T10:00:00"))
                .andExpect(jsonPath("$.data.items[1].settlementItemId").value(shipping))
                .andExpect(jsonPath("$.data.items[1].itemType").value("SHIPPING_FEE"))
                .andExpect(jsonPath("$.data.items[1].productName").value(nullValue()))
                .andExpect(jsonPath("$.data.items[1].feeRateBps").value(nullValue()))
                .andExpect(jsonPath("$.data.items[1].settleAmount").value(3_000));
    }

    @Test
    @DisplayName("[4.14] 남의 정산과 없는 정산은 똑같이 404 SETTLEMENT_NOT_FOUND (있는지도 알려주지 않음)")
    void othersSettlementIsNotFound() throws Exception {
        long others = settlements.pendingSettlement(sellerB, "2026-12-07 00:00:00", "2026-12-14 00:00:00", 10_000);

        asSellerA("/api/seller/settlements/" + others)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SETTLEMENT_NOT_FOUND"));
        asSellerA("/api/seller/settlements/999999999")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SETTLEMENT_NOT_FOUND"));
    }

    // =================================================================
    // 권한
    // =================================================================

    @Test
    @DisplayName("[A-01] 판매자가 아닌 회원은 403 SELLER_NOT_APPROVED, 로그인하지 않으면 401")
    void requiresApprovedSeller() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/api/seller/settlement-summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenOf(buyerId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SELLER_NOT_APPROVED"));
        mockMvc.perform(MockMvcRequestBuilders.get("/api/seller/settlements"))
                .andExpect(status().isUnauthorized());
    }

    // =================================================================
    // 도우미
    // =================================================================

    /** 정산의 지급 상태만 바꾼다 (진행 중·관리자 확인 대기는 paid_at이 없어 CHECK를 통과) */
    private void payoutStatus(long settlementId, String status) {
        jdbcTemplate.update("UPDATE payout SET status = ? WHERE settlement_id = ?", status, settlementId);
    }

    /** 판매자 A로 GET. params는 이름, 값, 이름, 값 … 순서 */
    private ResultActions asSellerA(String url, String... params) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.get(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenOf(sellerAMemberId));
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private static void expectInvalid(ResultActions result, String field) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fields[0].field").value(field));
    }

    private String tokenOf(long memberId) {
        return jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
    }
}