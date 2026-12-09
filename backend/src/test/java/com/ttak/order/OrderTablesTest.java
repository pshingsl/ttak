package com.ttak.order;

import com.ttak.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static com.ttak.order.OrderTestData.NOW;

/**
 * V8 마이그레이션(payment, seller_order, order_item)의 DB 제약.
 * 돈의 기록이라 "잘못된 조합이 저장될 수 없다"를 하나씩 확인한다.
 */
@IntegrationTest
@Transactional
class OrderTablesTest {

    @Autowired private JdbcTemplate jdbcTemplate;

    private OrderTestData data;
    private long buyerId;
    private long sellerId;
    private long productId;

    @BeforeEach
    void setUp() {
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("orderbuyer01");
        sellerId = data.seller("orderseller01", "3434343401");
        productId = data.product(sellerId);
    }

    // =================================================================
    // payment
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-05] 같은 주문번호는 두 번 저장할 수 없다 (uk_payment_order_no)")
    void orderNoIsUnique() {
        data.readyPayment(buyerId, "ORD-20261209-abc123", 13000);

        assertThatThrownBy(() -> data.readyPayment(buyerId, "ORD-20261209-abc123", 13000))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_payment_order_no");
    }

    @Test
    @DisplayName("[Toss 규칙] 주문번호는 영문·숫자·-·_ 6~64자만 (ck_payment_order_no, 길이 상한은 VARCHAR(64))")
    void orderNoFollowsTossRule() {
        // 글자 종류와 최소 길이는 CHECK(정규식)가 막는다
        assertRejected(() -> data.readyPayment(buyerId, "ORD1", 13000), "ck_payment_order_no");            // 5자
        assertRejected(() -> data.readyPayment(buyerId, "주문-20261209", 13000), "ck_payment_order_no");   // 한글
        assertRejected(() -> data.readyPayment(buyerId, "ORD 2026 1209", 13000), "ck_payment_order_no");   // 공백

        // 최대 길이는 칸 길이 VARCHAR(64)가 CHECK보다 먼저 막는다 ("Data too long for column 'order_no'")
        // MySQL은 칸 길이 → CHECK 순서로 검사해서, 65자는 CHECK까지 가지 않는다
        assertRejected(() -> data.readyPayment(buyerId, "A".repeat(65), 13000), "order_no");                // 65자

        // 경계값: 6자와 64자는 저장된다 (막는 쪽만 보면 "다 막는 버그"를 놓친다)
        assertThatNoException().isThrownBy(() -> data.readyPayment(buyerId, "ORD123", 13000));             // 6자
        assertThatNoException().isThrownBy(() -> data.readyPayment(buyerId, "B".repeat(64), 13000));        // 64자
    }

    @Test
    @DisplayName("[E-01] 결제 금액은 0보다 커야 한다 (ck_payment_total_amount)")
    void totalAmountPositive() {
        assertRejected(() -> data.readyPayment(buyerId, "ORD-20261209-zero00", 0), "ck_payment_total_amount");
    }

    @Test
    @DisplayName("[POL-25] 승인 상태면 승인 시각과 Toss 결제 번호가 있어야 한다 (ck_payment_approved)")
    void approvedRequiresPaymentKeyAndTime() {
        long paymentId = data.readyPayment(buyerId, "ORD-20261209-appr01", 13000);

        assertRejected(() -> jdbcTemplate.update(
                "UPDATE payment SET status = 'APPROVED' WHERE payment_id = ?", paymentId), "ck_payment_approved");
        assertRejected(() -> jdbcTemplate.update(
                        "UPDATE payment SET status = 'APPROVED', approved_at = ? WHERE payment_id = ?", NOW, paymentId),
                "ck_payment_approved");

        assertThatNoException().isThrownBy(() -> jdbcTemplate.update("""
                UPDATE payment SET status = 'APPROVED', approved_at = ?, pg_payment_key = 'tgen_test_key_01'
                WHERE payment_id = ?""", NOW, paymentId));
    }

    @Test
    @DisplayName("[POL-39] paymentKey만 저장하고 READY로 두는 것은 된다 (승인 요청 직전 저장)")
    void paymentKeyBeforeApproval() {
        long paymentId = data.readyPayment(buyerId, "ORD-20261209-key001", 13000);

        assertThatNoException().isThrownBy(() -> jdbcTemplate.update(
                "UPDATE payment SET pg_payment_key = 'tgen_test_key_02' WHERE payment_id = ?", paymentId));
    }

    @Test
    @DisplayName("[ERD payment] 하나의 Toss 결제 번호가 두 결제에 붙을 수 없다 (uk_payment_pg_payment_key)")
    void paymentKeyIsUnique() {
        long first = data.readyPayment(buyerId, "ORD-20261209-dup001", 13000);
        long second = data.readyPayment(buyerId, "ORD-20261209-dup002", 13000);
        jdbcTemplate.update("UPDATE payment SET pg_payment_key = 'tgen_same_key' WHERE payment_id = ?", first);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE payment SET pg_payment_key = 'tgen_same_key' WHERE payment_id = ?", second))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_payment_pg_payment_key");
    }

    // =================================================================
    // seller_order
    // =================================================================

    @Test
    @DisplayName("[POL-01] 한 결제 안에서 판매자마다 판매자별 주문은 하나 (uk_seller_order_payment_seller)")
    void oneSellerOrderPerSellerPerPayment() {
        long paymentId = data.readyPayment(buyerId, "ORD-20261209-so0001", 26000);
        data.sellerOrder(paymentId, sellerId, 10000, 3000);

        assertThatThrownBy(() -> data.sellerOrder(paymentId, sellerId, 10000, 3000))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_seller_order_payment_seller");
    }

    @Test
    @DisplayName("[T-13] 발송 상태면 택배사·송장번호·발송 시각이 있어야 한다 (ck_seller_order_shipped)")
    void shippedRequiresTracking() {
        long sellerOrderId = data.sellerOrder(data.readyPayment(buyerId, "ORD-20261209-ship01", 13000), sellerId, 10000, 3000);

        assertRejected(() -> jdbcTemplate.update(
                        "UPDATE seller_order SET status = 'SHIPPED' WHERE seller_order_id = ?", sellerOrderId),
                "ck_seller_order_shipped");
    }

    @Test
    @DisplayName("[T-14, POL-09] 배송 완료면 완료 시각과 처리자가 있어야 한다 (ck_seller_order_delivered)")
    void deliveredRequiresTime() {
        long sellerOrderId = data.sellerOrder(data.readyPayment(buyerId, "ORD-20261209-dlv001", 13000), sellerId, 10000, 3000);
        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'SHIPPED', courier = 'CJ', tracking_no = '123456789012', shipped_at = ?
                WHERE seller_order_id = ?""", NOW, sellerOrderId);

        assertRejected(() -> jdbcTemplate.update(
                        "UPDATE seller_order SET status = 'DELIVERED' WHERE seller_order_id = ?", sellerOrderId),
                "ck_seller_order_delivered");
    }

    @Test
    @DisplayName("[POL-07] 배송비 0원(무료 배송)은 되고, 음수는 안 된다 (ck_seller_order_shipping_fee)")
    void shippingFeeNotNegative() {
        long paymentId = data.readyPayment(buyerId, "ORD-20261209-fee001", 10000);

        assertThatNoException().isThrownBy(() -> data.sellerOrder(paymentId, sellerId, 10000, 0));
        long other = data.seller("orderseller02", "3434343402");
        assertRejected(() -> data.sellerOrder(paymentId, other, 10000, -1), "ck_seller_order_shipping_fee");
    }

    // =================================================================
    // order_item
    // =================================================================

    @Test
    @DisplayName("[E-01] 금액은 가격 × 수량과 같아야 한다 (ck_order_item_amount)")
    void amountMustEqualPriceTimesQuantity() {
        long sellerOrderId = data.sellerOrder(data.readyPayment(buyerId, "ORD-20261209-amt001", 23000), sellerId, 20000, 3000);

        assertRejected(() -> jdbcTemplate.update("""
                INSERT INTO order_item (seller_order_id, seller_id, product_id, product_name, unit_price, quantity, amount,
                                        category_id, fee_rate_bps, status, created_at, updated_at)
                VALUES (?, ?, ?, '상품', 10000, 2, 19999, 1, 1200, 'ORDERED', ?, ?)
                """, sellerOrderId, sellerId, productId, NOW, NOW), "ck_order_item_amount");

        assertThatNoException().isThrownBy(() -> data.orderItem(sellerOrderId, sellerId, productId, 10000, 2));
    }

    @Test
    @DisplayName("[9-0] 요율은 1 ~ 10000만 (ck_order_item_fee_rate)")
    void feeRateSanity() {
        long sellerOrderId = data.sellerOrder(data.readyPayment(buyerId, "ORD-20261209-rate01", 13000), sellerId, 10000, 3000);

        assertRejected(() -> jdbcTemplate.update("""
                INSERT INTO order_item (seller_order_id, seller_id, product_id, product_name, unit_price, quantity, amount,
                                        category_id, fee_rate_bps, status, created_at, updated_at)
                VALUES (?, ?, ?, '상품', 10000, 1, 10000, 1, 0, 'ORDERED', ?, ?)
                """, sellerOrderId, sellerId, productId, NOW, NOW), "ck_order_item_fee_rate");
    }

    @Test
    @DisplayName("[POL-09, POL-16] 확정 상태면 확정 시각·처리 시각·방식이 있어야 한다 (ck_order_item_confirmed)")
    void confirmedRequiresTimes() {
        long orderItemId = data.orderItem(
                data.sellerOrder(data.readyPayment(buyerId, "ORD-20261209-cfm001", 13000), sellerId, 10000, 3000),
                sellerId, productId, 10000, 1);

        assertRejected(() -> jdbcTemplate.update(
                        "UPDATE order_item SET status = 'CONFIRMED', confirmed_at = ? WHERE order_item_id = ?", NOW, orderItemId),
                "ck_order_item_confirmed");

        assertThatNoException().isThrownBy(() -> jdbcTemplate.update("""
                UPDATE order_item SET status = 'CONFIRMED', confirmed_at = ?, confirm_processed_at = ?, confirm_type = 'MANUAL'
                WHERE order_item_id = ?""", NOW, NOW, orderItemId));
    }

    @Test
    @DisplayName("[ERD product] 한 번이라도 주문된 상품은 지울 수 없다 (fk_order_item_product → 상품 삭제는 상태로)")
    void orderedProductCannotBeDeleted() {
        data.orderItem(data.sellerOrder(data.readyPayment(buyerId, "ORD-20261209-del001", 13000), sellerId, 10000, 3000),
                sellerId, productId, 10000, 1);

        assertRejected(() -> jdbcTemplate.update("DELETE FROM product WHERE product_id = ?", productId),
                "fk_order_item_product");
    }

    // -----------------------------------------------------------------
    // [9-1 약점 2 (나)] 판매자 불일치: A의 판매자별 주문에 B의 상품을 넣는 두 가지 방법이 모두 막히는지
    // -----------------------------------------------------------------

    @Test
    @DisplayName("[9-1 약점 2] 판매자 칸을 판매자별 주문(A)에 맞춰도, B의 상품이면 거부한다 (fk_order_item_product)")
    void otherSellersProductRejectedByProductKey() {
        long otherSellerId = data.seller("orderseller03", "3434343403");
        long otherProductId = data.product(otherSellerId);
        long sellerOrderId = data.sellerOrder(data.readyPayment(buyerId, "ORD-20261209-mix001", 13000), sellerId, 10000, 3000);

        // (판매자별 주문, A)는 있음 → 통과 / (B의 상품, A)는 없음 → 상품 쪽 외래 키가 막는다
        assertRejected(() -> data.orderItem(sellerOrderId, sellerId, otherProductId, 10000, 1),
                "fk_order_item_product");
    }

    @Test
    @DisplayName("[9-1 약점 2] 판매자 칸을 상품(B)에 맞춰도, A의 판매자별 주문이면 거부한다 (fk_order_item_seller_order)")
    void otherSellersProductRejectedBySellerOrderKey() {
        long otherSellerId = data.seller("orderseller04", "3434343404");
        long otherProductId = data.product(otherSellerId);
        long sellerOrderId = data.sellerOrder(data.readyPayment(buyerId, "ORD-20261209-mix002", 13000), sellerId, 10000, 3000);

        // (B의 상품, B)는 있음 → 통과 / (A의 판매자별 주문, B)는 없음 → 판매자별 주문 쪽 외래 키가 막는다
        assertRejected(() -> data.orderItem(sellerOrderId, otherSellerId, otherProductId, 10000, 1),
                "fk_order_item_seller_order");
    }

    /** CHECK·외래 키 위반은 DataAccessException 하위로 온다. 메시지에 제약 이름이 들어 있는지까지 확인한다 */
    private static void assertRejected(Runnable action, String constraintName) {
        assertThatThrownBy(action::run).isInstanceOf(DataAccessException.class).hasMessageContaining(constraintName);
    }
}