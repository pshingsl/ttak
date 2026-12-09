package com.ttak.order.controller;

import com.ttak.IntegrationTest;
import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.order.OrderTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 장바구니 API를 Security부터 DB까지 확인한다 (FR-ORD-01, FR-ORD-09, api.md 4.6-3).
 * 핵심: 자기 상품은 409(POL-38), 판매 중이 아닌 상품은 404, 남의 장바구니 줄은 404, 합계는 주문 가능한 상품만.
 */
@IntegrationTest
@Transactional
class CartControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private TtakPolicyProperties policy;

    private MockMvc mockMvc;
    private OrderTestData data;
    private long buyerId;
    private String buyerToken;
    private long sellerId;
    private long productId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("cartapibuyer01");
        buyerToken = tokenOf(buyerId);
        sellerId = data.seller("cartapiseller01", "5656565601");
        productId = data.product(sellerId);
    }

    // =================================================================
    // 담기
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-01] 담으면 200, 같은 상품을 또 담으면 새 줄이 아니라 수량이 더해진다")
    void addThenAddAgainMergesQuantity() throws Exception {
        add(buyerToken, productId, 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productId").value(productId))
                .andExpect(jsonPath("$.data.quantity").value(2));

        add(buyerToken, productId, 3)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(5));

        assertThat(rowCount(buyerId)).isEqualTo(1);
    }

    @Test
    @DisplayName("[FR-ORD-09, POL-38] 판매자가 자기 상품을 담으면 409 SELF_PURCHASE_NOT_ALLOWED, 장바구니는 비어 있다")
    void selfPurchaseRejected() throws Exception {
        long sellerMemberId = data.memberIdOfSeller(sellerId);

        add(tokenOf(sellerMemberId), productId, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SELF_PURCHASE_NOT_ALLOWED"));

        assertThat(rowCount(sellerMemberId)).isZero();
    }

    @Test
    @DisplayName("[FR-ORD-09] 판매자도 다른 판매자의 상품은 담을 수 있다")
    void sellerCanBuyOthersProduct() throws Exception {
        long otherSeller = data.seller("cartapiseller03", "5656565603");

        add(tokenOf(data.memberIdOfSeller(otherSeller)), productId, 1).andExpect(status().isOk());
    }

    @Test
    @DisplayName("[9-2] 판매 중지·삭제·없는 상품, 승인 상태가 아닌 판매자의 상품은 404 PRODUCT_NOT_FOUND")
    void notOrderableProductIs404() throws Exception {
        long stopped = data.product(sellerId, 10_000, 3_000, "STOPPED");
        long deleted = data.product(sellerId, 10_000, 3_000, "DELETED");
        long stoppedSeller = data.seller("cartapiseller02", "5656565602");
        long ofStoppedSeller = data.product(stoppedSeller);
        jdbcTemplate.update("UPDATE seller SET status = 'STOPPED' WHERE seller_id = ?", stoppedSeller);

        for (long id : new long[]{stopped, deleted, ofStoppedSeller, 999_999_999L}) {
            add(buyerToken, id, 1)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("PRODUCT_NOT_FOUND"));
        }
        assertThat(rowCount(buyerId)).isZero();
    }

    @Test
    @DisplayName("[E-01, 9-2] 합쳐서 99개까지는 되고, 넘으면 400(fields: quantity)이며 수량은 그대로다")
    void mergedQuantityLimit() throws Exception {
        add(buyerToken, productId, 90).andExpect(status().isOk());
        add(buyerToken, productId, 9).andExpect(jsonPath("$.data.quantity").value(99));

        add(buyerToken, productId, 1)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fields[0].field").value("quantity"));

        assertThat(quantityOf(buyerId, productId)).isEqualTo(99);
    }

    @Test
    @DisplayName("[E-01] 담는 수량이 0이거나 100이거나 빠지면 400")
    void addQuantityValidation() throws Exception {
        add(buyerToken, productId, 0).andExpect(status().isBadRequest());
        add(buyerToken, productId, 100).andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/cart-items").header(HttpHeaders.AUTHORIZATION, bearer(buyerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\": " + productId + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("quantity"));

        assertThat(rowCount(buyerId)).isZero();
    }

    @Test
    @DisplayName("[9-2] 장바구니가 상한(설정값)만큼 차면 새 상품은 400(fields: productId), 담긴 상품의 수량은 늘릴 수 있다")
    void cartItemLimit() throws Exception {
        // given: 상한만큼 서로 다른 상품을 담아 둔다
        int max = policy.cartMaxItems();
        long firstProduct = 0;
        for (int i = 0; i < max; i++) {
            long product = data.product(sellerId);
            if (i == 0) {
                firstProduct = product;
            }
            data.cartItem(buyerId, product, 1);
        }
        long newProduct = data.product(sellerId);

        // when & then
        add(buyerToken, newProduct, 1)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("productId"));
        add(buyerToken, firstProduct, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(2));
        assertThat(rowCount(buyerId)).isEqualTo(max);
    }

    // =================================================================
    // 조회
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-01, POL-07] 판매자별로 묶고, 배송비는 판매자마다 가장 큰 하나, 주문 불가 상품은 합계에서 뺀다")
    void cartGroupedBySeller() throws Exception {
        // given: 판매자 A에 지갑(10,000 × 2, 배송비 3,000), 벨트(5,000 × 1, 배송비 2,500), 판매 중지된 스카프
        //        판매자 B에 컵(8,000 × 1, 무료 배송). 담은 순서: 지갑, 벨트, 스카프, 컵
        long wallet = data.product(sellerId, 10_000, 3_000, "ON_SALE");
        long belt = data.product(sellerId, 5_000, 2_500, "ON_SALE");
        long scarf = data.product(sellerId, 20_000, 4_000, "ON_SALE");
        long sellerB = data.seller("cartapiseller04", "5656565604");
        long cup = data.product(sellerB, 8_000, 0, "ON_SALE");
        data.cartItem(buyerId, wallet, 2);
        data.cartItem(buyerId, belt, 1);
        data.cartItem(buyerId, scarf, 1);
        data.cartItem(buyerId, cup, 1);
        jdbcTemplate.update("UPDATE product SET status = 'STOPPED' WHERE product_id = ?", scarf);

        // when & then
        // 최근에 담은 컵의 판매자 B가 먼저, 묶음 안도 최근 것부터
        // A: 상품 25,000(스카프 제외), 배송비 3,000(스카프 4,000은 주문 불가라 제외) / B: 8,000, 0 → 합계 36,000
        getCart(buyerToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellerGroups.length()").value(2))
                .andExpect(jsonPath("$.data.sellerGroups[0].sellerId").value(sellerB))
                .andExpect(jsonPath("$.data.sellerGroups[0].itemAmount").value(8_000))
                .andExpect(jsonPath("$.data.sellerGroups[0].shippingFee").value(0))
                .andExpect(jsonPath("$.data.sellerGroups[1].sellerId").value(sellerId))
                .andExpect(jsonPath("$.data.sellerGroups[1].items.length()").value(3))
                .andExpect(jsonPath("$.data.sellerGroups[1].items[0].productId").value(scarf))
                .andExpect(jsonPath("$.data.sellerGroups[1].items[0].orderable").value(false))
                .andExpect(jsonPath("$.data.sellerGroups[1].items[2].amount").value(20_000))
                .andExpect(jsonPath("$.data.sellerGroups[1].itemAmount").value(25_000))
                .andExpect(jsonPath("$.data.sellerGroups[1].shippingFee").value(3_000))
                .andExpect(jsonPath("$.data.totalAmount").value(36_000));
    }

    @Test
    @DisplayName("[FR-ORD-01] 빈 장바구니는 빈 목록과 0원")
    void emptyCart() throws Exception {
        getCart(buyerToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellerGroups.length()").value(0))
                .andExpect(jsonPath("$.data.totalAmount").value(0));
    }

    @Test
    @DisplayName("[NFR-SEC-03] 다른 회원의 장바구니는 보이지 않는다")
    void othersCartIsNotVisible() throws Exception {
        data.cartItem(data.member("cartapibuyer03"), productId, 1);

        getCart(buyerToken).andExpect(jsonPath("$.data.sellerGroups.length()").value(0));
    }

    @Test
    @DisplayName("[API 1.1] 로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/api/cart-items")).andExpect(status().isUnauthorized());
    }

    // =================================================================
    // 수량 변경, 빼기
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-01] 수량을 바꾸면 그 수량이 된다. 100이면 400")
    void changeQuantity() throws Exception {
        long cartItemId = data.cartItem(buyerId, productId, 1);

        changeQuantity(buyerToken, cartItemId, 5)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quantity").value(5));
        changeQuantity(buyerToken, cartItemId, 100).andExpect(status().isBadRequest());

        assertThat(quantityOf(buyerId, productId)).isEqualTo(5);
    }

    @Test
    @DisplayName("[API 1.4] 남의 장바구니 줄이나 없는 줄을 바꾸거나 빼면 404 CART_ITEM_NOT_FOUND, 그 줄은 그대로")
    void othersCartItemIs404() throws Exception {
        long other = data.member("cartapibuyer02");
        long othersItem = data.cartItem(other, productId, 1);

        changeQuantity(buyerToken, othersItem, 5)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("CART_ITEM_NOT_FOUND"));
        remove(buyerToken, othersItem).andExpect(status().isNotFound());
        changeQuantity(buyerToken, 999_999_999L, 5).andExpect(status().isNotFound());

        assertThat(quantityOf(other, productId)).isEqualTo(1);
    }

    @Test
    @DisplayName("[FR-ORD-01] 빼면 200, 줄이 지워진다")
    void removeOwnItem() throws Exception {
        long cartItemId = data.cartItem(buyerId, productId, 1);

        remove(buyerToken, cartItemId).andExpect(status().isOk());

        assertThat(rowCount(buyerId)).isZero();
    }

    // =================================================================
    // 도우미
    // =================================================================

    private String tokenOf(long memberId) {
        return jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private ResultActions add(String token, long product, int quantity) throws Exception {
        return mockMvc.perform(post("/api/cart-items")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\": " + product + ", \"quantity\": " + quantity + "}"));
    }

    private ResultActions getCart(String token) throws Exception {
        return mockMvc.perform(get("/api/cart-items").header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private ResultActions changeQuantity(String token, long cartItemId, int quantity) throws Exception {
        return mockMvc.perform(patch("/api/cart-items/{id}", cartItemId)
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"quantity\": " + quantity + "}"));
    }

    private ResultActions remove(String token, long cartItemId) throws Exception {
        return mockMvc.perform(delete("/api/cart-items/{id}", cartItemId)
                .header(HttpHeaders.AUTHORIZATION, bearer(token)));
    }

    private int rowCount(long memberId) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM cart_item WHERE member_id = ?", Integer.class, memberId);
    }

    private int quantityOf(long memberId, long product) {
        return jdbcTemplate.queryForObject(
                "SELECT quantity FROM cart_item WHERE member_id = ? AND product_id = ?", Integer.class, memberId, product);
    }
}