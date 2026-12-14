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
 * V10 마이그레이션(settlement, payout, settlement_failure, settlement_item 외래 키)의 DB 제약.
 * 정산 금액: 판매 10,000 - 수수료 1,200 - 부가세 0 + 조정 0 + 이월 0 = 8,800
 */
@IntegrationTest
@Transactional
class SettlementTablesTest {

    private static final String NOW = OrderTestData.NOW;
    private static final String PERIOD_START = "2026-12-07 00:00:00";
    private static final String PERIOD_END = "2026-12-14 00:00:00";
    /** 가짜 암호문 30바이트 (실제 형식이 아니라 길이 CHECK만 통과하는 값) */
    private static final byte[] FAKE_ENC = new byte[30];

    @Autowired private JdbcTemplate jdbcTemplate;

    private OrderTestData data;
    private long sellerId;
    private long otherSellerId;

    @BeforeEach
    void setUp() {
        data = new OrderTestData(jdbcTemplate);
        sellerId = data.seller("stlv10seller01", "9393939301");
        otherSellerId = data.seller("stlv10seller02", "9393939302");
    }

    // =================================================================
    // settlement
    // =================================================================

    @Test
    @DisplayName("[T-40] 올바른 정산 예정(PENDING)은 저장된다")
    void validPending() {
        assertThatNoException().isThrownBy(() -> pending(sellerId, PERIOD_START, 8_800));
    }

    @Test
    @DisplayName("[NFR-INT-01, POL-29] 같은 판매자·같은 기간 정산은 하나뿐 (1차 확정 두 번 실행의 마지막 방어선)")
    void oneSettlementPerSellerPeriod() {
        pending(sellerId, PERIOD_START, 8_800);

        assertThatThrownBy(() -> pending(sellerId, PERIOD_START, 8_800))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_settlement_seller_period");
        assertThatNoException().isThrownBy(() -> pending(otherSellerId, PERIOD_START, 8_800));   // 다른 판매자는 됨
    }

    @Test
    @DisplayName("[ERD] 최종 금액 = 판매 - 수수료 - 부가세 + 조정 + 이월이 아니면 거부")
    void payoutAmountFormula() {
        assertRejected(() -> pending(sellerId, PERIOD_START, 8_801), "ck_settlement_payout_amount");
    }

    @Test
    @DisplayName("[T-41, POL-17] CONFIRMED인데 계좌·지급일·2차 확정 시각 중 하나라도 없으면 거부, 모두 있으면 저장")
    void confirmedRequiresSnapshot() {
        long id = pending(sellerId, PERIOD_START, 8_800);

        assertRejected(() -> jdbcTemplate.update("""
                UPDATE settlement SET status = 'CONFIRMED', second_confirmed_at = ?, payout_date = '2026-12-16'
                WHERE settlement_id = ?""", NOW, id), "ck_settlement_confirmed");   // 계좌 없음
        assertThatNoException().isThrownBy(() -> confirm(id));
    }

    @Test
    @DisplayName("[V12, POL-37] 가린 계좌번호는 암호문이 있을 때만. V12 전 정산처럼 암호문만 있고 가린 값이 없는 것은 허용")
    void maskedOnlyWithEnc() {
        long id = pending(sellerId, PERIOD_START, 8_800);

        assertRejected(() -> jdbcTemplate.update(
                        "UPDATE settlement SET account_number_masked = '000-***-***123' WHERE settlement_id = ?", id),
                "ck_settlement_masked");   // PENDING(암호문 없음)에 가린 값만
        assertThatNoException().isThrownBy(() -> confirm(id));   // 가린 값 없이 확정 (V12 전 정산)
    }

    @Test
    @DisplayName("[T-41] 0원 이하 정산은 CONFIRMED가 될 수 없다 (0원 이하는 이월, P2)")
    void confirmedRequiresPositiveAmount() {
        jdbcTemplate.update("""
                INSERT INTO settlement (seller_id, period_start, period_end, status, total_sale_amount, total_fee_amount,
                    total_fee_vat_amount, total_adjustment_amount, carry_over_amount, payout_amount, first_confirmed_at,
                    created_at, updated_at)
                VALUES (?, ?, ?, 'PENDING', 0, 0, 0, 0, 0, 0, ?, ?, ?)""",
                sellerId, PERIOD_START, PERIOD_END, NOW, NOW, NOW);   // 금액 0원 정산 예정
        long id = data.lastId();

        assertRejected(() -> confirm(id), "ck_settlement_confirmed");
    }

    @Test
    @DisplayName("[POL-24] HELD면 보류 사유가 있어야 하고, HELD가 아니면 보류 사유가 없어야 한다")
    void holdReasonOnlyWhenHeld() {
        long id = pending(sellerId, PERIOD_START, 8_800);

        assertRejected(() -> jdbcTemplate.update("UPDATE settlement SET status = 'HELD' WHERE settlement_id = ?", id),
                "ck_settlement_hold_reason");
        assertRejected(() -> jdbcTemplate.update(
                "UPDATE settlement SET hold_reason = 'ADMIN' WHERE settlement_id = ?", id), "ck_settlement_hold_reason");
    }

    // =================================================================
    // payout
    // =================================================================

    @Test
    @DisplayName("[T-50] 정산 하나에 지급 하나, 금액은 0보다 커야 한다")
    void payoutOnePerSettlementAndPositive() {
        long settlementId = confirmed(sellerId);
        payout(settlementId, sellerId, 8_800);

        assertThatThrownBy(() -> payout(settlementId, sellerId, 8_800))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_payout_settlement");
        long another = confirmed(otherSellerId);
        assertRejected(() -> payout(another, otherSellerId, 0), "ck_payout_amount");
    }

    @Test
    @DisplayName("[판매자 일치] 지급의 판매자가 정산의 판매자와 다르면 거부 (복합 외래 키)")
    void payoutSellerMustMatch() {
        long settlementId = confirmed(sellerId);

        assertRejected(() -> payout(settlementId, otherSellerId, 8_800), "fk_payout_settlement");
    }

    @Test
    @DisplayName("[T-53] PAID면 지급 완료 시각이 있어야 한다")
    void paidRequiresPaidAt() {
        long payoutId = payout(confirmed(sellerId), sellerId, 8_800);

        assertRejected(() -> jdbcTemplate.update("UPDATE payout SET status = 'PAID' WHERE payout_id = ?", payoutId),
                "ck_payout_paid");
    }

    // =================================================================
    // settlement_item 외래 키 (V9에서 미뤄 둔 것, 10-0 결정 1)
    // =================================================================

    @Test
    @DisplayName("[10-0 결정 1] 정산 항목을 없는 정산이나 다른 판매자의 정산에 넣으면 거부, 자기 정산에는 들어간다")
    void settlementItemForeignKey() {
        long itemId = saleItem();
        long mine = pending(sellerId, PERIOD_START, 8_800);
        long others = pending(otherSellerId, PERIOD_START, 8_800);

        assertRejected(() -> settle(itemId, 999_999_999L), "fk_settlement_item_settlement");
        assertRejected(() -> settle(itemId, others), "fk_settlement_item_settlement");
        assertThatNoException().isThrownBy(() -> settle(itemId, mine));
    }

    // =================================================================
    // settlement_failure
    // =================================================================

    @Test
    @DisplayName("[11-0 결정] 정산 실패 기록은 실행 ID·Job 이름·판매자·기간·오류 종류로 저장된다")
    void failureRecord() {
        assertThatNoException().isThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO settlement_failure (job_execution_id, job_name, seller_id, period_start, error_message, created_at)
                VALUES (1, 'settlementFirstConfirmJob', ?, ?, 'DataIntegrityViolationException', ?)""",
                sellerId, PERIOD_START, NOW));
    }

    // =================================================================

    private long pending(long seller, String periodStart, long payoutAmount) {
        jdbcTemplate.update("""
                INSERT INTO settlement (seller_id, period_start, period_end, status, total_sale_amount, total_fee_amount,
                    total_fee_vat_amount, total_adjustment_amount, carry_over_amount, payout_amount, first_confirmed_at,
                    created_at, updated_at)
                VALUES (?, ?, ?, 'PENDING', 10000, 1200, 0, 0, 0, ?, ?, ?, ?)""",
                seller, periodStart, PERIOD_END, payoutAmount, NOW, NOW, NOW);
        return data.lastId();
    }

    private void confirm(long settlementId) {
        jdbcTemplate.update("""
                UPDATE settlement SET status = 'CONFIRMED', second_confirmed_at = ?, payout_date = '2026-12-16',
                       bank_code = '004', account_number_enc = ?, account_holder = '홍길동'
                WHERE settlement_id = ?""", NOW, FAKE_ENC, settlementId);
    }

    private long confirmed(long seller) {
        long id = pending(seller, PERIOD_START, 8_800);
        confirm(id);
        return id;
    }

    private long payout(long settlementId, long seller, long amount) {
        jdbcTemplate.update("""
                INSERT INTO payout (settlement_id, seller_id, amount, payout_date, status, created_at, updated_at)
                VALUES (?, ?, ?, '2026-12-16', 'READY', ?, ?)""", settlementId, seller, amount, NOW, NOW);
        return data.lastId();
    }

    /** 판매자의 판매 항목 하나 (PAYABLE). V9 테스트와 같은 값 */
    private long saleItem() {
        long buyer = data.member("stlv10buyer01");
        long product = data.product(sellerId);
        long sellerOrderId = data.sellerOrder(data.readyPayment(buyer, "ORD-20261214-v10001", 13000), sellerId, 10000, 3000);
        long orderItemId = data.orderItem(sellerOrderId, sellerId, product, 10000, 1);
        jdbcTemplate.update("""
                INSERT INTO settlement_item (seller_id, item_type, order_item_id, sale_amount, fee_amount, fee_vat_amount,
                    settle_amount, fee_rate_bps, confirmed_at, origin_period_start, status, created_at, updated_at)
                VALUES (?, 'SALE', ?, 10000, 1200, 0, 8800, 1200, ?, ?, 'PAYABLE', ?, ?)""",
                sellerId, orderItemId, NOW, PERIOD_START, NOW, NOW);
        return data.lastId();
    }

    private void settle(long settlementItemId, long settlementId) {
        jdbcTemplate.update("UPDATE settlement_item SET status = 'SETTLED', settlement_id = ? WHERE settlement_item_id = ?",
                settlementId, settlementItemId);
    }

    private static void assertRejected(Runnable action, String constraintName) {
        assertThatThrownBy(action::run).isInstanceOf(DataAccessException.class).hasMessageContaining(constraintName);
    }
}