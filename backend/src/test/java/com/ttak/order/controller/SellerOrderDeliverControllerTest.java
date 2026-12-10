package com.ttak.order.controller;

import com.ttak.IntegrationTest;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 배송 완료 (FR-DLV-02, T-14, POL-09, api.md 4.10).
 * 핵심: 판매자는 발송 24시간 뒤부터, 관리자는 바로(작업 기록), 주문 상품마다 자동 확정 시각, 다시 요청은 200.
 *
 * 시각: 발송 12/10 09:00:00 → 판매자 가능 12/11 09:00:00 → 자동 확정 12/18 00:00 (12/11 + 7일)
 */
@IntegrationTest
@Transactional
class SellerOrderDeliverControllerTest {

    private static final String SHIPPED_AT = "2026-12-10T09:00:00";
    private static final String ONE_DAY_LATER = "2026-12-11T09:00:00";
    private static final String AUTO_CONFIRM_AT = "2026-12-18T00:00:00";

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private AdminMapper adminMapper;
    @Autowired private TestClock clock;

    private MockMvc mockMvc;
    private OrderTestData data;
    private long buyerId;
    private long sellerA;
    private long sellerAMemberId;
    private long adminId;
    private int orderSeq;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset(SHIPPED_AT);   // 시계는 테스트끼리 같이 쓴다. 앞 테스트가 옮겨 둔 시각에서 시작하지 않게
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("dlvbuyer01");
        sellerA = data.seller("dlvseller01", "8888888801");
        sellerAMemberId = data.memberIdOfSeller(sellerA);

        Admin admin = Admin.create("dlvadmin01", "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "배송관리자", LocalDateTime.of(2026, 12, 7, 10, 0));
        adminMapper.insert(admin);
        adminId = admin.getAdminId();
    }

    // =================================================================
    // 판매자
    // =================================================================

    @Test
    @DisplayName("[T-14, POL-09] 판매자: 발송 24시간 뒤 배송 완료 → DELIVERED(SELLER), 모든 주문 상품에 자동 확정 시각")
    void sellerDelivers() throws Exception {
        long sellerOrderId = shippedOrder(sellerA, 2);
        clock.reset(ONE_DAY_LATER);

        sellerDeliver(sellerOrderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellerOrderId").value(sellerOrderId))
                .andExpect(jsonPath("$.data.status").value("DELIVERED"))
                .andExpect(jsonPath("$.data.deliveredAt").value(ONE_DAY_LATER))
                .andExpect(jsonPath("$.data.autoConfirmAt").value(AUTO_CONFIRM_AT));

        Map<String, Object> row = row(sellerOrderId);
        assertThat(row.get("status")).isEqualTo("DELIVERED");
        assertThat(row.get("delivered_by_type")).isEqualTo("SELLER");
        assertThat(autoConfirmTimes(sellerOrderId))
                .containsExactly(LocalDateTime.parse(AUTO_CONFIRM_AT), LocalDateTime.parse(AUTO_CONFIRM_AT));
        assertThat(auditLogCount(sellerOrderId)).isZero();   // 판매자 처리는 관리자 작업 기록이 없다
    }

    @Test
    @DisplayName("[POL-09] 판매자: 발송 24시간 1초 전이면 409 DELIVERY_TOO_EARLY, 아무것도 바뀌지 않는다")
    void sellerTooEarly() throws Exception {
        long sellerOrderId = shippedOrder(sellerA, 1);
        clock.reset("2026-12-11T08:59:59");

        sellerDeliver(sellerOrderId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DELIVERY_TOO_EARLY"));

        assertThat(row(sellerOrderId).get("status")).isEqualTo("SHIPPED");
        assertThat(autoConfirmTimes(sellerOrderId)).containsOnlyNulls();
    }

    @Test
    @DisplayName("[T-14] 발송 전(결제 완료) 주문은 409 SELLER_ORDER_NOT_SHIPPED")
    void notShipped() throws Exception {
        long sellerOrderId = paidOrder(sellerA, 1);
        clock.reset(ONE_DAY_LATER);

        sellerDeliver(sellerOrderId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SELLER_ORDER_NOT_SHIPPED"));
    }

    @Test
    @DisplayName("[10-3 결정] 배송 완료를 다시 누르면 200, 완료 시각·자동 확정 시각은 처음 값 그대로")
    void sellerAgainIsOk() throws Exception {
        long sellerOrderId = shippedOrder(sellerA, 1);
        clock.reset(ONE_DAY_LATER);
        sellerDeliver(sellerOrderId).andExpect(status().isOk());
        clock.advance(Duration.ofDays(1));   // 하루 뒤에 다시 눌러도 날짜가 밀리지 않아야 한다

        sellerDeliver(sellerOrderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deliveredAt").value(ONE_DAY_LATER))
                .andExpect(jsonPath("$.data.autoConfirmAt").value(AUTO_CONFIRM_AT));
        assertThat(autoConfirmTimes(sellerOrderId)).containsExactly(LocalDateTime.parse(AUTO_CONFIRM_AT));
    }

    @Test
    @DisplayName("[API 1.4] 남의 주문과 없는 주문은 404 SELLER_ORDER_NOT_FOUND")
    void othersOrderIsNotFound() throws Exception {
        long othersOrder = shippedOrder(data.seller("dlvseller02", "8888888802"), 1);
        clock.reset(ONE_DAY_LATER);

        for (long id : new long[]{othersOrder, 999_999_999L}) {
            sellerDeliver(id)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("SELLER_ORDER_NOT_FOUND"));
        }
        assertThat(row(othersOrder).get("status")).isEqualTo("SHIPPED");
    }

    // =================================================================
    // 관리자
    // =================================================================

    @Test
    @DisplayName("[T-14, E-05] 관리자: 발송 1분 뒤에도 바로 배송 완료(ADMIN), 작업 기록 1건 (SHIPPED → DELIVERED)")
    void adminDeliversImmediately() throws Exception {
        long sellerOrderId = shippedOrder(sellerA, 1);
        clock.reset("2026-12-10T09:01:00");

        adminDeliver(sellerOrderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"))
                .andExpect(jsonPath("$.data.autoConfirmAt").value("2026-12-17T00:00:00"));

        assertThat(row(sellerOrderId).get("delivered_by_type")).isEqualTo("ADMIN");
        Map<String, Object> log = jdbcTemplate.queryForMap("""
                SELECT admin_id, action_type, JSON_UNQUOTE(JSON_EXTRACT(before_value, '$.status')) AS before_status,
                       JSON_UNQUOTE(JSON_EXTRACT(after_value, '$.status')) AS after_status
                FROM admin_audit_log WHERE target_type = 'SELLER_ORDER' AND target_id = ?""", sellerOrderId);
        assertThat(((Number) log.get("admin_id")).longValue()).isEqualTo(adminId);
        assertThat(log.get("action_type")).isEqualTo("SELLER_ORDER_DELIVER");
        assertThat(log.get("before_status")).isEqualTo("SHIPPED");
        assertThat(log.get("after_status")).isEqualTo("DELIVERED");
    }

    @Test
    @DisplayName("[10-3 결정] 관리자가 처리한 뒤 관리자·판매자가 다시 눌러도 200, 작업 기록은 1건 그대로")
    void againAfterAdmin() throws Exception {
        long sellerOrderId = shippedOrder(sellerA, 1);
        clock.reset("2026-12-10T09:01:00");
        adminDeliver(sellerOrderId).andExpect(status().isOk());
        clock.reset(ONE_DAY_LATER);

        adminDeliver(sellerOrderId).andExpect(status().isOk());
        sellerDeliver(sellerOrderId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deliveredAt").value("2026-12-10T09:01:00"));

        assertThat(row(sellerOrderId).get("delivered_by_type")).isEqualTo("ADMIN");
        assertThat(auditLogCount(sellerOrderId)).isEqualTo(1);
    }

    @Test
    @DisplayName("[T-14] 관리자도 발송 전 주문은 409 SELLER_ORDER_NOT_SHIPPED, 없는 주문은 404")
    void adminRejections() throws Exception {
        long paid = paidOrder(sellerA, 1);
        clock.reset(ONE_DAY_LATER);

        adminDeliver(paid)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SELLER_ORDER_NOT_SHIPPED"));
        adminDeliver(999_999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SELLER_ORDER_NOT_FOUND"));
        assertThat(auditLogCount(paid)).isZero();
    }

    @Test
    @DisplayName("[API 1.2] 관리자 API는 회원(판매자) 토큰이면 403")
    void adminApiRequiresAdmin() throws Exception {
        long sellerOrderId = shippedOrder(sellerA, 1);

        mockMvc.perform(post("/api/admin/seller-orders/{id}/deliver", sellerOrderId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenOf(sellerAMemberId, UserType.MEMBER)))
                .andExpect(status().isForbidden());
        assertThat(row(sellerOrderId).get("status")).isEqualTo("SHIPPED");
    }

    // =================================================================
    // 도우미
    // =================================================================

    /** 결제 완료(PAID) 판매자별 주문. 주문 상품 itemCount개 */
    private long paidOrder(long sellerId, int itemCount) {
        long paymentId = data.readyPayment(buyerId, "ORD-20261210-dlv" + (++orderSeq), 10_000L * itemCount + 3_000);
        long sellerOrderId = data.sellerOrder(paymentId, sellerId, 10_000L * itemCount, 3_000);
        for (int i = 0; i < itemCount; i++) {
            data.orderItem(sellerOrderId, sellerId, data.product(sellerId), 10_000, 1);
        }
        data.approvePayment(paymentId);
        return sellerOrderId;
    }

    /** 12/10 09:00:00에 발송된(SHIPPED) 판매자별 주문. 발송 API는 10-2 테스트가 확인했다 */
    private long shippedOrder(long sellerId, int itemCount) {
        long sellerOrderId = paidOrder(sellerId, itemCount);
        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'SHIPPED', courier = 'CJ', tracking_no = '123456789012', shipped_at = ?
                WHERE seller_order_id = ?""", LocalDateTime.parse(SHIPPED_AT), sellerOrderId);
        return sellerOrderId;
    }

    private Map<String, Object> row(long sellerOrderId) {
        return jdbcTemplate.queryForMap(
                "SELECT status, delivered_by_type FROM seller_order WHERE seller_order_id = ?", sellerOrderId);
    }

    private List<LocalDateTime> autoConfirmTimes(long sellerOrderId) {
        return jdbcTemplate.queryForList(
                "SELECT auto_confirm_at FROM order_item WHERE seller_order_id = ? ORDER BY order_item_id",
                LocalDateTime.class, sellerOrderId);
    }

    private int auditLogCount(long sellerOrderId) {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM admin_audit_log WHERE target_type = 'SELLER_ORDER' AND target_id = ?""",
                Integer.class, sellerOrderId);
    }

    /**
     * 토큰은 요청할 때마다 지금 시계로 새로 만든다.
     * JwtProvider가 테스트 시계로 발급·만료를 계산해서, setUp에서 만든 토큰은 clock.reset·advance로
     * 하루를 넘기면 만료(유효 30분)되어 401이 난다 (10-3에서 실제로 실패함)
     */
    private ResultActions sellerDeliver(long sellerOrderId) throws Exception {
        return mockMvc.perform(post("/api/seller/orders/{id}/deliver", sellerOrderId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenOf(sellerAMemberId, UserType.MEMBER)));
    }

    private ResultActions adminDeliver(long sellerOrderId) throws Exception {
        return mockMvc.perform(post("/api/admin/seller-orders/{id}/deliver", sellerOrderId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenOf(adminId, UserType.ADMIN)));
    }

    private String tokenOf(long id, UserType type) {
        return jwtProvider.createAccessToken(new AuthUser(id, type));
    }
}