package com.ttak.settlement;

import com.ttak.IntegrationTest;
import com.ttak.order.OrderTestData;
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

/**
 * V9 마이그레이션(settlement_item)의 DB 제약. 정산의 원장이라 "잘못된 조합이 저장될 수 없다"를 하나씩 확인한다.
 * 판매 항목 예: 10,000원, 요율 12% → 수수료 1,200, 정산 8,800
 */
@IntegrationTest
@Transactional
class SettlementItemTablesTest {

    private static final String NOW = OrderTestData.NOW;
    private static final String PERIOD = "2026-12-07 00:00:00";

    @Autowired private JdbcTemplate jdbcTemplate;

    private OrderTestData data;
    private long sellerId;
    private long sellerOrderId;
    private long orderItemId;

    @BeforeEach
    void setUp() {
        data = new OrderTestData(jdbcTemplate);
        long buyer = data.member("stlbuyer01");
        sellerId = data.seller("stlseller01", "8585858501");
        long product = data.product(sellerId);
        sellerOrderId = data.sellerOrder(data.readyPayment(buyer, "ORD-20261210-stl001", 13000), sellerId, 10000, 3000);
        orderItemId = data.orderItem(sellerOrderId, sellerId, product, 10000, 1);
    }

    @Test
    @DisplayName("[T-30] 올바른 판매 항목과 배송비 항목은 저장된다")
    void validItems() {
        assertThatNoException().isThrownBy(() -> sale(sellerId, orderItemId, 10000, 1200, 8800, 1200));
        assertThatNoException().isThrownBy(() -> shippingFee(sellerId, sellerOrderId, 3000, 0));
    }

    @Test
    @DisplayName("[ERD, POL-07] 같은 주문 상품의 판매 항목, 같은 판매자별 주문의 배송비 항목은 하나뿐")
    void oneItemPerSource() {
        sale(sellerId, orderItemId, 10000, 1200, 8800, 1200);
        shippingFee(sellerId, sellerOrderId, 3000, 0);

        assertThatThrownBy(() -> sale(sellerId, orderItemId, 10000, 1200, 8800, 1200))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_settlement_item_order_item_type");
        assertThatThrownBy(() -> shippingFee(sellerId, sellerOrderId, 3000, 0))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_settlement_item_seller_order_type");
    }

    @Test
    @DisplayName("[10-0 결정 2] 정산 항목의 판매자가 주문 상품·판매자별 주문의 판매자와 다르면 거부 (복합 외래 키)")
    void sellerMustMatch() {
        long otherSeller = data.seller("stlseller02", "8585858502");

        assertRejected(() -> sale(otherSeller, orderItemId, 10000, 1200, 8800, 1200), "fk_settlement_item_order_item");
        assertRejected(() -> shippingFee(otherSeller, sellerOrderId, 3000, 0), "fk_settlement_item_seller_order");
    }

    @Test
    @DisplayName("[ERD 항목 종류] 판매 항목에 판매자별 주문 칸까지 채우면 거부 (연결 칸은 정확히 하나)")
    void exactlyOneLink() {
        assertRejected(() -> jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, order_item_id, seller_order_id, sale_amount, fee_amount,
                    fee_vat_amount, settle_amount, fee_rate_bps, confirmed_at, origin_period_start, status, created_at, updated_at)
                VALUES (?, 'SALE', ?, ?, 10000, 1200, 0, 8800, 1200, ?, ?, 'PAYABLE', ?, ?)""",
                sellerId, orderItemId, sellerOrderId, NOW, PERIOD, NOW, NOW), "ck_settlement_item_link");
    }

    @Test
    @DisplayName("[POL-05, POL-07] 판매 항목은 요율이 있어야 하고, 배송비 항목은 요율이 없어야 한다")
    void feeRateOnlyForSale() {
        assertRejected(() -> sale(sellerId, orderItemId, 10000, 1200, 8800, null), "ck_settlement_item_fee_rate");
        assertRejected(() -> sale(sellerId, orderItemId, 10000, 1200, 8800, 0), "ck_settlement_item_fee_rate");
        assertRejected(() -> sale(sellerId, orderItemId, 10000, 1200, 8800, 10001), "ck_settlement_item_fee_rate");
        assertRejected(() -> jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, seller_order_id, sale_amount, fee_amount, fee_vat_amount,
                    settle_amount, fee_rate_bps, confirmed_at, origin_period_start, status, created_at, updated_at)
                VALUES (?, 'SHIPPING_FEE', ?, 3000, 0, 0, 3000, 1200, ?, ?, 'PAYABLE', ?, ?)""",
                sellerId, sellerOrderId, NOW, PERIOD, NOW, NOW), "ck_settlement_item_fee_rate");
    }

    @Test
    @DisplayName("[POL-04] 정산 금액은 판매 금액 - 수수료 - 부가세와 같아야 한다")
    void settleAmountFormula() {
        assertRejected(() -> sale(sellerId, orderItemId, 10000, 1200, 8801, 1200), "ck_settlement_item_settle_amount");
    }

    @Test
    @DisplayName("[POL-04] 판매 항목의 판매 금액은 양수, 수수료는 0 이상")
    void saleSign() {
        assertRejected(() -> sale(sellerId, orderItemId, -10000, -1200, -8800, 1200), "ck_settlement_item_sign");
    }

    @Test
    @DisplayName("[POL-07] 배송비 항목에는 수수료가 붙지 않는다")
    void noFeeOnShipping() {
        assertRejected(() -> shippingFee(sellerId, sellerOrderId, 3000, 300), "ck_settlement_item_shipping_no_fee");
    }

    @Test
    @DisplayName("[T-31] SETTLED인데 정산 ID가 없으면 거부, PAYABLE인데 정산 ID가 있으면 거부")
    void settledRequiresSettlementId() {
        long itemId = sale(sellerId, orderItemId, 10000, 1200, 8800, 1200);

        assertRejected(() -> jdbcTemplate.update(
                        "UPDATE settlement_item SET status = 'SETTLED' WHERE settlement_item_id = ?", itemId),
                "ck_settlement_item_settled");
        assertRejected(() -> jdbcTemplate.update(
                        "UPDATE settlement_item SET settlement_id = 1 WHERE settlement_item_id = ?", itemId),
                "ck_settlement_item_settled");
    }

    // =================================================================

    private long sale(long seller, long orderItem, long sale, long fee, long settle, Integer rateBps) {
        jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, order_item_id, sale_amount, fee_amount, fee_vat_amount,
                    settle_amount, fee_rate_bps, confirmed_at, origin_period_start, status, created_at, updated_at)
                VALUES (?, 'SALE', ?, ?, ?, 0, ?, ?, ?, ?, 'PAYABLE', ?, ?)""",
                seller, orderItem, sale, fee, settle, rateBps, NOW, PERIOD, NOW, NOW);
        return data.lastId();
    }

    private long shippingFee(long seller, long sellerOrder, long amount, long fee) {
        jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, seller_order_id, sale_amount, fee_amount, fee_vat_amount,
                    settle_amount, fee_rate_bps, confirmed_at, origin_period_start, status, created_at, updated_at)
                VALUES (?, 'SHIPPING_FEE', ?, ?, ?, 0, ?, NULL, ?, ?, 'PAYABLE', ?, ?)""",
                seller, sellerOrder, amount, fee, amount - fee, NOW, PERIOD, NOW, NOW);
        return data.lastId();
    }

    private static void assertRejected(Runnable action, String constraintName) {
        assertThatThrownBy(action::run).isInstanceOf(DataAccessException.class).hasMessageContaining(constraintName);
    }
}