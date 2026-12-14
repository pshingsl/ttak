package com.ttak.settlement;

import com.ttak.order.OrderTestData;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 정산 조회 테스트용 데이터를 DB에 바로 넣는다. 1차·2차 확정 흐름은 배치 테스트(11-1, 11-2)가 확인했다.
 * CHECK 제약을 지키는 값만 넣는다 (ck_settlement_payout_amount, ck_settlement_confirmed, ck_settlement_item_settled).
 * 계좌 암호문·예금주는 가짜 값이다 (CLAUDE.md: 테스트 데이터에는 가짜 값만)
 */
public class SettlementTestData {

    private final JdbcTemplate jdbcTemplate;
    private final OrderTestData order;
    private final long buyerId;
    private int orderSeq;

    public SettlementTestData(JdbcTemplate jdbcTemplate, OrderTestData order, long buyerId) {
        this.jdbcTemplate = jdbcTemplate;
        this.order = order;
        this.buyerId = buyerId;
    }

    /** 1차 확정만 된 정산 (PENDING). 판매 금액 sale, 수수료 12% */
    public long pendingSettlement(long sellerId, String periodStart, String periodEnd, long sale) {
        long fee = sale * 1_200 / 10_000;
        jdbcTemplate.update("""
                INSERT INTO settlement (seller_id, period_start, period_end, status, total_sale_amount, total_fee_amount,
                    total_fee_vat_amount, total_adjustment_amount, carry_over_amount, payout_amount, first_confirmed_at,
                    created_at, updated_at)
                VALUES (?, ?, ?, 'PENDING', ?, ?, 0, 0, 0, ?, ?, ?, ?)""",
                sellerId, periodStart, periodEnd, sale, fee, sale - fee, periodEnd, periodEnd, periodEnd);
        return lastId();
    }

    /** 2차 확정된 정산 (CONFIRMED): 계좌 고정(가짜), 지급일, 지급 대기(READY) 지급도 함께 */
    public long confirmedSettlement(long sellerId, String periodStart, String periodEnd, long sale, String payoutDate) {
        long settlementId = pendingSettlement(sellerId, periodStart, periodEnd, sale);
        jdbcTemplate.update("""
                UPDATE settlement SET status = 'CONFIRMED', payout_date = ?, bank_code = '004', account_number_enc = ?,
                    account_number_masked = '000-***-***123', account_holder = '테스트예금주', second_confirmed_at = ?
                WHERE settlement_id = ?""", payoutDate, new byte[30], periodEnd, settlementId);
        jdbcTemplate.update("""
                INSERT INTO payout (settlement_id, seller_id, amount, payout_date, status, created_at, updated_at)
                SELECT settlement_id, seller_id, payout_amount, payout_date, 'READY', second_confirmed_at, second_confirmed_at
                FROM settlement WHERE settlement_id = ?""", settlementId);
        return settlementId;
    }

    /** 판매 항목 (요율 12%). settlementId가 null이면 정산 대기(PAYABLE), 있으면 그 정산에 들어감(SETTLED) */
    public long saleItem(long sellerId, Long settlementId, String confirmedAt, long amount) {
        long paymentId = order.readyPayment(buyerId, "ORD-20261214-stq" + (++orderSeq), amount + 3_000);
        long sellerOrderId = order.sellerOrder(paymentId, sellerId, amount, 3_000);
        long orderItemId = order.orderItem(sellerOrderId, sellerId, order.product(sellerId), amount, 1);
        long fee = amount * 1_200 / 10_000;
        jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, order_item_id, sale_amount, fee_amount, fee_vat_amount,
                    settle_amount, fee_rate_bps, confirmed_at, origin_period_start, status, settlement_id,
                    created_at, updated_at)
                VALUES (?, 'SALE', ?, ?, ?, 0, ?, 1200, ?, ?, ?, ?, ?, ?)""",
                sellerId, orderItemId, amount, fee, amount - fee, confirmedAt, confirmedAt,
                settlementId == null ? "PAYABLE" : "SETTLED", settlementId, confirmedAt, confirmedAt);
        return lastId();
    }

    /** 배송비 항목 (수수료 없음). 판매자별 주문을 새로 만든다 */
    public long shippingFeeItem(long sellerId, long settlementId, String confirmedAt, long fee) {
        long paymentId = order.readyPayment(buyerId, "ORD-20261214-stq" + (++orderSeq), fee + 10_000);
        long sellerOrderId = order.sellerOrder(paymentId, sellerId, 10_000, fee);
        jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, seller_order_id, sale_amount, fee_amount, fee_vat_amount,
                    settle_amount, confirmed_at, origin_period_start, status, settlement_id, created_at, updated_at)
                VALUES (?, 'SHIPPING_FEE', ?, ?, 0, 0, ?, ?, ?, 'SETTLED', ?, ?, ?)""",
                sellerId, sellerOrderId, fee, fee, confirmedAt, confirmedAt, settlementId, confirmedAt, confirmedAt);
        return lastId();
    }

    /**
     * 구매 확정된 주문 상품 하나 (정산 항목은 만들지 않음). 정합성 점검이 "항목 없는 확정 상품"(NFR-INT-02)을 잡는지 볼 때 쓴다.
     * 실제 구매 확정은 항목을 같은 트랜잭션에서 만들어서(10-4) 정상 흐름으로는 이런 데이터가 생기지 않는다
     */
    public long confirmedOrderItemWithoutSettlementItem(long sellerId, String confirmedAt, long amount) {
        long paymentId = order.readyPayment(buyerId, "ORD-20261214-stq" + (++orderSeq), amount + 3_000);
        long sellerOrderId = order.sellerOrder(paymentId, sellerId, amount, 3_000);
        long orderItemId = order.orderItem(sellerOrderId, sellerId, order.product(sellerId), amount, 1);
        jdbcTemplate.update("""
                UPDATE order_item SET status = 'CONFIRMED', confirmed_at = ?, confirm_processed_at = ?, confirm_type = 'MANUAL'
                WHERE order_item_id = ?""", confirmedAt, confirmedAt, orderItemId);
        return orderItemId;
    }

    /** 판매자의 현재 정산 계좌 (2차 확정용). 암호문은 가짜 바이트 30개, 실제 계좌번호는 쓰지 않는다 */
    public void account(long sellerId) {
        jdbcTemplate.update("""
                INSERT INTO seller_account (seller_id, bank_code, account_number_enc, account_number_masked,
                    account_holder, active_flag, created_at)
                VALUES (?, '004', ?, '000-***-***000', '테스트예금주', 1, '2026-01-01 00:00:00')""", sellerId, new byte[30]);
    }

    private long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}