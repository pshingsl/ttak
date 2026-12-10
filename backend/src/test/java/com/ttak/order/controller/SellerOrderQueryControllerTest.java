package com.ttak.order.controller;

import com.ttak.IntegrationTest;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.order.OrderTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 판매자 주문 목록 (FR-DLV-03, api.md 4.9-1).
 * 핵심: 결제된 내 주문만 보인다, 상품은 주문별로 묶여 나온다, 배송지는 배송 완료 전까지만 (10-1 결정).
 *
 * 데이터는 DB에 바로 넣는다 (OrderTestData). 주문 생성·승인 흐름은 9-3·9-5 테스트가 이미 확인했다.
 */
@IntegrationTest
@Transactional
class SellerOrderQueryControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;

    private MockMvc mockMvc;
    private OrderTestData data;
    private long buyerId;
    private long sellerA;
    private long sellerB;
    private String sellerAToken;
    private int orderSeq;   // 주문번호를 겹치지 않게 (uk_payment_order_no)

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("sobuyer01");
        sellerA = data.seller("soseller01", "8686868601");
        sellerB = data.seller("soseller02", "8686868602");
        sellerAToken = tokenOf(data.memberIdOfSeller(sellerA));
    }

    // =================================================================
    // 보이는 주문
    // =================================================================

    @Test
    @DisplayName("[FR-DLV-03, 10-1] 결제된 내 주문만 최신순. 결제 전(PAYMENT_PENDING)과 결제 실패로 취소된 주문은 안 보인다")
    void listShowsPaidOrdersOfMine() throws Exception {
        long older = order("APPROVED", sellerA)[0];
        order("READY", sellerA);                                   // 결제창을 닫음 → PAYMENT_PENDING
        order("FAILED", sellerA);                                  // 결제 거절 → CANCELED
        long[] shared = order("APPROVED", sellerA, sellerB);       // 한 결제에 A, B 판매자

        orders(sellerAToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].sellerOrderId").value(shared[0]))
                .andExpect(jsonPath("$.data.content[0].status").value("PAID"))
                .andExpect(jsonPath("$.data.content[0].paidAt").value("2026-12-09T10:00:00"))
                .andExpect(jsonPath("$.data.content[1].sellerOrderId").value(older));

        // 같은 결제라도 B는 자기 판매자별 주문만 본다
        orders(tokenOf(data.memberIdOfSeller(sellerB)))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].sellerOrderId").value(shared[1]));
    }

    @Test
    @DisplayName("[10-1 결정] 주문 상품은 판매자별 주문마다 묶여 order_item_id 순서로 나온다. 요율은 없다")
    void itemsAreGroupedPerSellerOrder() throws Exception {
        long sellerOrderId = order("APPROVED", sellerA)[0];
        long second = data.orderItem(sellerOrderId, sellerA, data.product(sellerA), 5_000, 2);
        long other = order("APPROVED", sellerA)[0];

        orders(sellerAToken)
                .andExpect(jsonPath("$.data.content[0].sellerOrderId").value(other))
                .andExpect(jsonPath("$.data.content[0].items.length()").value(1))
                .andExpect(jsonPath("$.data.content[1].items.length()").value(2))
                .andExpect(jsonPath("$.data.content[1].items[1].orderItemId").value(second))
                .andExpect(jsonPath("$.data.content[1].items[1].quantity").value(2))
                .andExpect(jsonPath("$.data.content[1].items[1].amount").value(10000))
                .andExpect(jsonPath("$.data.content[1].items[1].status").value("ORDERED"))
                .andExpect(jsonPath("$.data.content[1].items[1].feeRateBps").doesNotExist());
    }

    @Test
    @DisplayName("[10-1 결정] 배송지는 결제 완료·발송 상태에서만 보이고, 배송 완료면 null")
    void addressOnlyUntilDelivered() throws Exception {
        long paid = order("APPROVED", sellerA)[0];
        long shipped = order("APPROVED", sellerA)[0];
        ship(shipped);
        long delivered = order("APPROVED", sellerA)[0];
        deliver(delivered);

        orders(sellerAToken)
                .andExpect(jsonPath("$.data.content[0].sellerOrderId").value(delivered))
                .andExpect(jsonPath("$.data.content[0].shippingAddress").value(nullValue()))
                .andExpect(jsonPath("$.data.content[0].deliveredAt").value("2026-12-11T09:00:00"))
                .andExpect(jsonPath("$.data.content[1].sellerOrderId").value(shipped))
                .andExpect(jsonPath("$.data.content[1].shippingAddress.receiver").value("홍길동"))
                .andExpect(jsonPath("$.data.content[1].courier").value("CJ"))
                .andExpect(jsonPath("$.data.content[2].sellerOrderId").value(paid))
                .andExpect(jsonPath("$.data.content[2].shippingAddress.zipCode").value("01234"))
                .andExpect(jsonPath("$.data.content[2].shippingAddress.phone").value("01000000000"));
    }

    // =================================================================
    // 조건과 쪽 나누기
    // =================================================================

    @Test
    @DisplayName("[FR-DLV-03] 상태별 조회. CANCELED로 찾아도 결제 실패로 취소된 주문은 나오지 않는다")
    void filterByStatus() throws Exception {
        long paid = order("APPROVED", sellerA)[0];
        long shipped = order("APPROVED", sellerA)[0];
        ship(shipped);
        order("FAILED", sellerA);

        orders(sellerAToken, "status", "PAID")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].sellerOrderId").value(paid));
        orders(sellerAToken, "status", "SHIPPED")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].sellerOrderId").value(shipped))
                .andExpect(jsonPath("$.data.content[0].trackingNo").value("123456789012"));
        orders(sellerAToken, "status", "CANCELED")
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    @DisplayName("[10-1] status=PAYMENT_PENDING과 없는 상태 이름은 400")
    void rejectsInvalidStatus() throws Exception {
        for (String value : new String[]{"PAYMENT_PENDING", "SOLD"}) {
            orders(sellerAToken, "status", value)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                    .andExpect(jsonPath("$.error.fields[0].field").value("status"));
        }
    }

    @Test
    @DisplayName("[API 1.5] 쪽 나누기: size=1, page=1이면 두 번째로 최신인 주문. size 101이면 400")
    void paging() throws Exception {
        long older = order("APPROVED", sellerA)[0];
        order("APPROVED", sellerA);

        orders(sellerAToken, "page", "1", "size", "1")
                .andExpect(jsonPath("$.data.content.length()").value(1))
                .andExpect(jsonPath("$.data.content[0].sellerOrderId").value(older))
                .andExpect(jsonPath("$.data.totalPages").value(2));
        orders(sellerAToken, "size", "101").andExpect(status().isBadRequest());
    }

    // =================================================================
    // 권한
    // =================================================================

    @Test
    @DisplayName("[A-01] 판매자가 아닌 회원은 403 SELLER_NOT_APPROVED, 로그인하지 않으면 401")
    void requiresApprovedSeller() throws Exception {
        orders(tokenOf(buyerId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SELLER_NOT_APPROVED"));
        mockMvc.perform(get("/api/seller/orders")).andExpect(status().isUnauthorized());
    }

    // =================================================================
    // 도우미
    // =================================================================

    /**
     * 결제 하나를 만들고 판매자마다 판매자별 주문(상품 1개)을 붙인 뒤, 결제 결과에 맞게 상태를 바꾼다.
     * @param result READY(결제창 닫음), APPROVED(승인), FAILED(거절)
     * @return 판매자별 주문 ID들 (sellers 순서)
     */
    private long[] order(String result, long... sellers) {
        String orderNo = "ORD-20261210-sel" + (++orderSeq);
        long paymentId = data.readyPayment(buyerId, orderNo, 13_000L * sellers.length);
        long[] sellerOrderIds = new long[sellers.length];
        for (int i = 0; i < sellers.length; i++) {
            sellerOrderIds[i] = data.sellerOrder(paymentId, sellers[i], 10_000, 3_000);
            data.orderItem(sellerOrderIds[i], sellers[i], data.product(sellers[i]), 10_000, 1);
        }
        switch (result) {
            case "APPROVED" -> {
                jdbcTemplate.update("""
                        UPDATE payment SET status = 'APPROVED', pg_payment_key = ?, approved_at = ? WHERE payment_id = ?""",
                        "tgen_seller_" + paymentId, OrderTestData.NOW, paymentId);
                jdbcTemplate.update("UPDATE seller_order SET status = 'PAID' WHERE payment_id = ?", paymentId);
            }
            case "FAILED" -> {
                jdbcTemplate.update("""
                        UPDATE payment SET status = 'FAILED', failure_code = 'REJECT_CARD_COMPANY' WHERE payment_id = ?""",
                        paymentId);
                jdbcTemplate.update("UPDATE seller_order SET status = 'CANCELED' WHERE payment_id = ?", paymentId);
            }
            default -> { }   // READY: 그대로 (PAYMENT_PENDING)
        }
        return sellerOrderIds;
    }

    /** 발송 상태로 (ck_seller_order_shipped: 택배사·송장번호·발송 시각 필요). 발송 API는 10-2 */
    private void ship(long sellerOrderId) {
        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'SHIPPED', courier = 'CJ', tracking_no = '123456789012',
                       shipped_at = '2026-12-10 09:00:00'
                WHERE seller_order_id = ?""", sellerOrderId);
    }

    /** 배송 완료 상태로 (ck_seller_order_delivered: 완료 시각·처리자 필요). 배송 완료 API는 10-3 */
    private void deliver(long sellerOrderId) {
        ship(sellerOrderId);
        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'DELIVERED', delivered_at = '2026-12-11 09:00:00', delivered_by_type = 'SELLER'
                WHERE seller_order_id = ?""", sellerOrderId);
    }

    /** GET /api/seller/orders. params는 이름, 값, 이름, 값 … 순서 */
    private ResultActions orders(String token, String... params) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/seller/orders")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mockMvc.perform(request);
    }

    private String tokenOf(long memberId) {
        return jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
    }
}