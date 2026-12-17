package com.ttak.demo.service;

import com.ttak.IntegrationTest;
import com.ttak.common.crypto.AccountNumberCipher;
import com.ttak.common.time.TestClock;
import com.ttak.demo.domain.DemoCatalog;
import com.ttak.demo.domain.DemoDataException;
import com.ttak.demo.dto.DemoResetResult;
import com.ttak.order.OrderTestData;
import com.ttak.product.storage.ImageStorage;
import com.ttak.settlement.SettlementTestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 데모 데이터 만들기·초기화 (FR-AUTH-07, S-10, ERD 0장, #13 결정).
 * 요구사항의 확인 방법 "데모 계정으로 로그인되는지, 데모가 아닌 회원의 데이터가 그대로 남는지"를 자동으로 본다.
 *
 * [다른 아이디·상품 ID를 쓰는 이유] 실제 설정(demobuyer, demoseller, 상품 1·2·3)은 다른 테스트가 쓰는 데이터와 부딪힌다.
 * 그래서 이 클래스만 설정을 바꾼다 (Spring 문맥이 하나 더 뜬다).
 * 데모 초기화는 실제로 커밋돼야 의미가 있어서 @Transactional 없이, 끝나면 지운다.
 */
@IntegrationTest
@TestPropertySource(properties = {
        "ttak.demo.login-ids=tdemobuyer,tdemoseller",
        "ttak.demo.protected-product-ids=900001,900002,900003",
        "ttak.demo.seed.seller-login-id=tdemoseller"
})
class DemoDataServiceTest {

    private static final List<Long> BASE_IDS = List.of(900001L, 900002L, 900003L);
    private static final List<String> LOGIN_IDS = List.of("tdemobuyer", "tdemoseller", "tdemoother01", "tdemoothers01");

    @Autowired private DemoDataService service;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AccountNumberCipher cipher;
    @Autowired private ImageStorage imageStorage;
    @Autowired private WebApplicationContext context;
    @Autowired private TestClock clock;

    private OrderTestData data;
    private int orderSeq;

    @BeforeEach
    void setUp() {
        clock.reset("2026-12-17T04:00:00");
        data = new OrderTestData(jdbcTemplate);
    }

    @AfterEach
    void cleanUp() {
        String members = "SELECT member_id FROM member WHERE login_id IN ('tdemobuyer','tdemoseller','tdemoother01','tdemoothers01')";
        String sellers = "SELECT seller_id FROM seller WHERE member_id IN (" + members + ")";
        // MySQL은 지우는 테이블을 같은 문장의 하위 질의에서 읽지 못해, 한 단계씩 지운다
        jdbcTemplate.update("DELETE FROM settlement_item WHERE seller_id IN (" + sellers + ")");
        jdbcTemplate.update("DELETE pa FROM payout_attempt pa JOIN payout p ON p.payout_id = pa.payout_id WHERE p.seller_id IN (" + sellers + ")");
        jdbcTemplate.update("DELETE FROM payout WHERE seller_id IN (" + sellers + ")");
        jdbcTemplate.update("DELETE FROM settlement WHERE seller_id IN (" + sellers + ")");
        jdbcTemplate.update("DELETE oi FROM order_item oi JOIN seller_order so ON so.seller_order_id = oi.seller_order_id "
                + "JOIN payment p ON p.payment_id = so.payment_id WHERE p.member_id IN (" + members + ")");
        jdbcTemplate.update("DELETE so FROM seller_order so JOIN payment p ON p.payment_id = so.payment_id WHERE p.member_id IN (" + members + ")");
        jdbcTemplate.update("DELETE FROM payment WHERE member_id IN (" + members + ")");
        jdbcTemplate.update("DELETE FROM cart_item WHERE member_id IN (" + members + ")");
        jdbcTemplate.update("DELETE FROM product_image WHERE seller_id IN (" + sellers + ")");
        jdbcTemplate.update("DELETE FROM product WHERE seller_id IN (" + sellers + ")");
        jdbcTemplate.update("DELETE FROM seller_account WHERE seller_id IN (" + sellers + ")");
        jdbcTemplate.update("DELETE FROM seller WHERE member_id IN (" + members + ")");
        jdbcTemplate.update("DELETE FROM refresh_token WHERE member_id IN (" + members + ")");
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?, ?, ?)", LOGIN_IDS.toArray());
    }

    @Test
    @DisplayName("[FR-AUTH-07] 처음 상태: 구매자·승인된 판매자, 공개 비밀번호로 로그인, 이 서버 키로 암호화한 가짜 계좌, 기본 상품 3개와 대표 이미지")
    void createsBaseState() throws Exception {
        service.ensureBaseState();

        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        for (String loginId : List.of("tdemobuyer", "tdemoseller")) {
            mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"loginId\":\"" + loginId + "\",\"password\":\"demo1234!\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.accessToken").isNotEmpty());
        }

        long sellerId = demoSellerId();
        assertThat(one("SELECT status FROM seller WHERE seller_id = ?", sellerId)).isEqualTo("APPROVED");
        byte[] enc = jdbcTemplate.queryForObject(
                "SELECT account_number_enc FROM seller_account WHERE seller_id = ? AND active_flag = 1", byte[].class, sellerId);
        assertThat(cipher.decrypt(enc)).isEqualTo(DemoCatalog.ACCOUNT_NUMBER);
        assertThat(one("SELECT account_number_masked FROM seller_account WHERE seller_id = ? AND active_flag = 1", sellerId))
                .isEqualTo("110-***-***123");

        assertThat(jdbcTemplate.queryForList("SELECT product_id FROM product WHERE seller_id = ? AND status = 'ON_SALE' ORDER BY product_id",
                Long.class, sellerId)).isEqualTo(BASE_IDS);
        for (long productId : BASE_IDS) {
            String key = jdbcTemplate.queryForObject(
                    "SELECT storage_key FROM product_image WHERE product_id = ? AND is_main = TRUE AND sort_order = 0",
                    String.class, productId);
            assertThat(imageStorage.load(key)).isPresent();
        }
    }

    @Test
    @DisplayName("[FR-AUTH-07] 두 번 불러도 같다 (켤 때마다 불림): 회원 2명, 판매자 1명, 현재 계좌 1개, 기본 상품·이미지 3개씩")
    void ensureIsIdempotent() {
        service.ensureBaseState();
        service.ensureBaseState();

        long sellerId = demoSellerId();
        assertThat(count("SELECT COUNT(*) FROM member WHERE login_id IN ('tdemobuyer','tdemoseller')")).isEqualTo(2);
        assertThat(count("SELECT COUNT(*) FROM seller_account WHERE seller_id = " + sellerId)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM product WHERE seller_id = " + sellerId)).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM product_image WHERE seller_id = " + sellerId)).isEqualTo(3);
    }

    @Test
    @DisplayName("[S-10, ERD 0장] 초기화: 데모가 낀 결제·정산·지급·장바구니·추가 상품·이미지 파일은 지우고 기본 상품은 되돌림. 데모가 아닌 회원의 데이터는 그대로")
    void resetWipesOnlyDemoActivity() {
        service.ensureBaseState();
        long demoBuyer = memberId("tdemobuyer");
        long demoSeller = demoSellerId();
        long otherBuyer = data.member("tdemoother01");
        long otherSeller = data.seller("tdemoothers01", "9090909031");

        // 데모 활동: 데모 구매자 → 데모 판매자 (정산·지급까지), 다른 구매자 → 데모 판매자 (확정 전)
        long demoSettlement = new SettlementTestData(jdbcTemplate, data, demoBuyer)
                .confirmedSettlement(demoSeller, "2025-05-05 00:00:00", "2025-05-12 00:00:00", 10_000, "2025-05-14");
        sale(demoBuyer, demoSeller, demoSettlement);
        sale(otherBuyer, demoSeller, null);
        // 데모가 아닌 활동: 다른 구매자 → 다른 판매자 (정산·지급까지)
        long otherSettlement = new SettlementTestData(jdbcTemplate, data, otherBuyer)
                .confirmedSettlement(otherSeller, "2025-05-05 00:00:00", "2025-05-12 00:00:00", 10_000, "2025-05-14");
        long otherPayment = sale(otherBuyer, otherSeller, otherSettlement);
        long otherProduct = data.product(otherSeller);
        data.cartItem(demoBuyer, otherProduct, 1);
        data.cartItem(otherBuyer, BASE_IDS.get(0), 1);   // 다른 회원이 담은 데모 상품
        data.cartItem(otherBuyer, otherProduct, 1);       // 남아야 함
        // 데모 판매자가 바꾼 것: 기본 상품 이름·판매 중지, 새 이미지 업로드
        jdbcTemplate.update("UPDATE product SET name = '바뀐 이름', status = 'STOPPED' WHERE product_id = ?", BASE_IDS.get(0));
        String uploadedKey = "products/2026/12/" + UUID.randomUUID() + ".png";
        imageStorage.save(uploadedKey, new byte[]{1, 2, 3});
        jdbcTemplate.update("INSERT INTO product_image (seller_id, storage_key, content_type, size_bytes, created_at) "
                + "VALUES (?, ?, 'image/png', 3, '2026-12-16 10:00:00')", demoSeller, uploadedKey);

        DemoResetResult result = service.reset();

        assertThat(result.paymentCount()).isEqualTo(2);
        assertThat(result.productCount()).isEqualTo(2);   // sale()이 만든 데모 판매자 상품 2개
        // 데모 쪽은 지워짐
        assertThat(count("SELECT COUNT(*) FROM payment WHERE member_id = " + demoBuyer)).isZero();
        assertThat(count("SELECT COUNT(*) FROM seller_order WHERE seller_id = " + demoSeller)).isZero();
        assertThat(count("SELECT COUNT(*) FROM settlement WHERE seller_id = " + demoSeller)).isZero();
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = " + demoSeller)).isZero();
        assertThat(jdbcTemplate.queryForList("SELECT product_id FROM product WHERE seller_id = ? ORDER BY product_id",
                Long.class, demoSeller)).isEqualTo(BASE_IDS);
        assertThat(one("SELECT name FROM product WHERE product_id = ?", BASE_IDS.get(0))).isEqualTo("데모 기본 반팔 티셔츠");
        assertThat(one("SELECT status FROM product WHERE product_id = ?", BASE_IDS.get(0))).isEqualTo("ON_SALE");
        assertThat(result.deletedImageKeys()).containsExactly(uploadedKey);
        assertThat(imageStorage.load(uploadedKey)).isEmpty();
        // 데모가 아닌 쪽은 그대로
        assertThat(count("SELECT COUNT(*) FROM payment WHERE payment_id = " + otherPayment)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM settlement_item WHERE seller_id = " + otherSeller)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM settlement WHERE settlement_id = " + otherSettlement)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = " + otherSeller)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForList("SELECT product_id FROM cart_item WHERE member_id = ?", Long.class, otherBuyer))
                .containsExactly(otherProduct);
        assertThat(count("SELECT COUNT(*) FROM cart_item WHERE member_id = " + demoBuyer)).isZero();
        // 데모 계정은 남아 있다 (다시 로그인할 수 있게)
        assertThat(count("SELECT COUNT(*) FROM member WHERE login_id IN ('tdemobuyer','tdemoseller')")).isEqualTo(2);
    }

    @Test
    @DisplayName("[#13 결정] 데모 구매자의 결제가 다른 판매자의 정산에 이미 들어갔으면 초기화를 멈추고 아무것도 지우지 않는다")
    void resetStopsWhenOtherSellerSettlementInvolved() {
        service.ensureBaseState();
        long demoBuyer = memberId("tdemobuyer");
        long demoSeller = demoSellerId();
        long otherSeller = data.seller("tdemoothers01", "9090909031");
        long otherSettlement = new SettlementTestData(jdbcTemplate, data, demoBuyer)
                .confirmedSettlement(otherSeller, "2025-05-05 00:00:00", "2025-05-12 00:00:00", 10_000, "2025-05-14");
        long paymentId = sale(demoBuyer, otherSeller, otherSettlement);
        long extraProduct = data.product(demoSeller);

        assertThatThrownBy(() -> service.reset())
                .isInstanceOf(DemoDataException.class)
                .hasMessageContaining("정산 항목이 1개");

        assertThat(count("SELECT COUNT(*) FROM payment WHERE payment_id = " + paymentId)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM product WHERE product_id = " + extraProduct)).isEqualTo(1);   // 롤백됨
    }

    @Test
    @DisplayName("[#13] 기본 상품 ID를 다른 판매자가 쓰고 있으면 멈추고 아무것도 만들지 않는다 (남의 상품을 바꾸지 않음)")
    void stopsWhenBaseProductIdTaken() {
        long otherSeller = data.seller("tdemoothers01", "9090909031");
        jdbcTemplate.update("""
                INSERT INTO product (product_id, seller_id, category_id, name, price, shipping_fee, status, created_at, updated_at)
                VALUES (?, ?, 1, '남의 상품', 10000, 0, 'ON_SALE', '2026-12-16 10:00:00', '2026-12-16 10:00:00')""",
                BASE_IDS.get(0), otherSeller);

        assertThatThrownBy(() -> service.ensureBaseState())
                .isInstanceOf(DemoDataException.class)
                .hasMessageContaining(String.valueOf(BASE_IDS.get(0)));

        assertThat(count("SELECT COUNT(*) FROM member WHERE login_id IN ('tdemobuyer','tdemoseller')")).isZero();
        assertThat(one("SELECT name FROM product WHERE product_id = ?", BASE_IDS.get(0))).isEqualTo("남의 상품");
    }

    // =================================================================

    /**
     * 판매 한 건: 결제 → 판매자별 주문 → 주문 상품(판매자의 새 상품) → 판매 정산 항목.
     * settlementId가 있으면 그 정산에 들어간 항목(SETTLED), 없으면 정산 대기(PAYABLE). 주문번호는 이 테스트만의 접두사
     * @return paymentId
     */
    private long sale(long buyerId, long sellerId, Long settlementId) {
        long paymentId = data.readyPayment(buyerId, "ORD-20261217-dmo" + (++orderSeq) + "-" + System.nanoTime(), 13_000);
        long sellerOrderId = data.sellerOrder(paymentId, sellerId, 10_000, 3_000);
        long orderItemId = data.orderItem(sellerOrderId, sellerId, data.product(sellerId), 10_000, 1);
        jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, order_item_id, sale_amount, fee_amount, fee_vat_amount,
                    settle_amount, fee_rate_bps, confirmed_at, origin_period_start, status, settlement_id, created_at, updated_at)
                VALUES (?, 'SALE', ?, 10000, 1200, 0, 8800, 1200, '2025-05-06 00:00:00', '2025-05-05 00:00:00', ?, ?,
                    '2025-05-06 00:00:00', '2025-05-06 00:00:00')""",
                sellerId, orderItemId, settlementId == null ? "PAYABLE" : "SETTLED", settlementId);
        return paymentId;
    }

    private long memberId(String loginId) {
        return jdbcTemplate.queryForObject("SELECT member_id FROM member WHERE login_id = ?", Long.class, loginId);
    }

    private long demoSellerId() {
        return jdbcTemplate.queryForObject("SELECT seller_id FROM seller WHERE member_id = ?", Long.class, memberId("tdemoseller"));
    }

    private String one(String sql, Object arg) {
        return jdbcTemplate.queryForObject(sql, String.class, arg);
    }

    private int count(String sql) {
        return jdbcTemplate.queryForObject(sql, Integer.class);
    }
}