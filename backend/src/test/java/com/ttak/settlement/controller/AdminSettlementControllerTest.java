package com.ttak.settlement.controller;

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
 * 관리자 정산 API (FR-STL-10, api.md 4.16). 판매자 API와 같은 조건 + 판매자 고르기, 응답에 판매자 정보.
 * 상세의 계좌는 은행 코드·예금주만 (11-3 결정: 계좌번호는 복호화하지 않음).
 *
 * [다른 판매자의 정산이 섞이는 문제] 관리자 전체 목록은 DB의 모든 정산을 본다. 커밋 모드 테스트가 지우지 못한 정산이 있어도
 * 흔들리지 않게, 전체 목록은 이 테스트만 쓰는 기간(2025년)으로 거른다.
 */
@IntegrationTest
@Transactional
class AdminSettlementControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private AdminMapper adminMapper;
    @Autowired private TestClock clock;

    private MockMvc mockMvc;
    private SettlementTestData settlements;
    private long buyerId;
    private long sellerA;
    private long sellerB;
    private long adminId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset("2026-12-14T10:00:00");
        OrderTestData data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("stqadmbuyer01");
        sellerA = data.seller("stqadmseller01", "9797979701");
        sellerB = data.seller("stqadmseller02", "9797979702");
        settlements = new SettlementTestData(jdbcTemplate, data, buyerId);

        Admin admin = Admin.create("stqadmin01", "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "정산관리자", LocalDateTime.of(2026, 12, 7, 10, 0));
        adminMapper.insert(admin);
        adminId = admin.getAdminId();
    }

    @Test
    @DisplayName("[4.16] 모든 판매자의 정산을 기간 시작이 늦은 것부터, 같으면 판매자 순서. 판매자 ID·상호가 붙는다")
    void listAll() throws Exception {
        long aOld = settlements.pendingSettlement(sellerA, "2025-03-03 00:00:00", "2025-03-10 00:00:00", 10_000);
        long aNew = settlements.pendingSettlement(sellerA, "2025-03-10 00:00:00", "2025-03-17 00:00:00", 10_000);
        long bNew = settlements.pendingSettlement(sellerB, "2025-03-10 00:00:00", "2025-03-17 00:00:00", 10_000);

        asAdmin("/api/admin/settlements", "from", "2025-01-01", "to", "2026-01-01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(3))
                .andExpect(jsonPath("$.data.content[0].settlementId").value(aNew))
                .andExpect(jsonPath("$.data.content[0].sellerId").value(sellerA))
                .andExpect(jsonPath("$.data.content[0].businessName").value("주문공방"))
                .andExpect(jsonPath("$.data.content[1].settlementId").value(bNew))
                .andExpect(jsonPath("$.data.content[2].settlementId").value(aOld));
    }

    @Test
    @DisplayName("[4.16] sellerId로 한 판매자만, status로 상태만")
    void filterBySellerAndStatus() throws Exception {
        settlements.pendingSettlement(sellerA, "2025-03-03 00:00:00", "2025-03-10 00:00:00", 10_000);
        long aConfirmed = settlements.confirmedSettlement(sellerA, "2025-03-10 00:00:00", "2025-03-17 00:00:00",
                10_000, "2025-03-19");
        settlements.pendingSettlement(sellerB, "2025-03-10 00:00:00", "2025-03-17 00:00:00", 10_000);

        asAdmin("/api/admin/settlements", "sellerId", String.valueOf(sellerA))
                .andExpect(jsonPath("$.data.totalElements").value(2));
        asAdmin("/api/admin/settlements", "sellerId", String.valueOf(sellerA), "status", "CONFIRMED")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].settlementId").value(aConfirmed))
                .andExpect(jsonPath("$.data.content[0].payoutDate").value("2025-03-19"));
    }

    @Test
    @DisplayName("[4.16, 11-3 결정] 상세: 판매자 정보 + 확정 시각 + 고정 계좌의 은행 코드·예금주 + 항목. 계좌번호 칸은 없다")
    void detail() throws Exception {
        long settlementId = settlements.confirmedSettlement(sellerB, "2025-03-10 00:00:00", "2025-03-17 00:00:00",
                10_000, "2025-03-19");
        settlements.saleItem(sellerB, settlementId, "2025-03-11 10:00:00", 10_000);

        asAdmin("/api/admin/settlements/" + settlementId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellerId").value(sellerB))
                .andExpect(jsonPath("$.data.businessName").value("주문공방"))
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.bankCode").value("004"))
                .andExpect(jsonPath("$.data.accountHolder").value("테스트예금주"))
                .andExpect(jsonPath("$.data.firstConfirmedAt").value("2025-03-17T00:00:00"))
                .andExpect(jsonPath("$.data.secondConfirmedAt").value("2025-03-17T00:00:00"))
                .andExpect(jsonPath("$.data.accountNumberEnc").doesNotExist())
                .andExpect(jsonPath("$.data.accountNumber").doesNotExist())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].settleAmount").value(8_800));
    }

    @Test
    @DisplayName("[4.16] 2차 확정 전(PENDING) 상세는 계좌·2차 확정 시각이 null. 없는 정산은 404")
    void pendingDetailAndNotFound() throws Exception {
        long settlementId = settlements.pendingSettlement(sellerA, "2025-03-10 00:00:00", "2025-03-17 00:00:00",
                10_000);

        asAdmin("/api/admin/settlements/" + settlementId)
                .andExpect(jsonPath("$.data.bankCode").value(nullValue()))
                .andExpect(jsonPath("$.data.accountHolder").value(nullValue()))
                .andExpect(jsonPath("$.data.secondConfirmedAt").value(nullValue()));
        asAdmin("/api/admin/settlements/999999999")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SETTLEMENT_NOT_FOUND"));
    }

    @Test
    @DisplayName("[권한] 회원(판매자 포함) 토큰은 403")
    void requiresAdmin() throws Exception {
        long sellerMemberId = jdbcTemplate.queryForObject("SELECT member_id FROM seller WHERE seller_id = ?",
                Long.class, sellerA);
        mockMvc.perform(MockMvcRequestBuilders.get("/api/admin/settlements")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtProvider.createAccessToken(
                                new AuthUser(sellerMemberId, UserType.MEMBER))))
                .andExpect(status().isForbidden());
    }

    // =================================================================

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