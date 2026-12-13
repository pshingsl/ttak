package com.ttak.settlement.service;

import com.ttak.IntegrationTest;
import com.ttak.order.OrderTestData;
import com.ttak.settlement.SettlementTestData;
import com.ttak.settlement.domain.SettlementConsistencyReport;
import com.ttak.settlement.domain.SettlementPeriod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 정합성 점검 쿼리 (requirements.md NFR-INT-02 ~ 04, 11-4). 맞는 데이터는 통과하고, 틀린 데이터는 종류별로 잡는지.
 *
 * 틀린 데이터는 정상 흐름으로는 만들 수 없어서(CHECK·트랜잭션이 막음) DB에 바로 넣는다.
 * 기간은 다른 테스트가 쓰지 않는 2025-06-02 주 (점검은 기간 하나만 본다, 11-4 결정)
 */
@IntegrationTest
@Transactional
class SettlementConsistencyServiceTest {

    private static final String START = "2025-06-02 00:00:00";
    private static final String END = "2025-06-09 00:00:00";
    private static final SettlementPeriod PERIOD = new SettlementPeriod(
            LocalDateTime.of(2025, 6, 2, 0, 0), LocalDateTime.of(2025, 6, 9, 0, 0));

    @Autowired private SettlementConsistencyService service;
    @Autowired private JdbcTemplate jdbcTemplate;

    private SettlementTestData settlements;
    private long sellerA;
    private long sellerB;

    @BeforeEach
    void setUp() {
        OrderTestData data = new OrderTestData(jdbcTemplate);
        long buyerId = data.member("stcbuyer01");
        sellerA = data.seller("stcseller01", "9898989801");
        sellerB = data.seller("stcseller02", "9898989802");
        settlements = new SettlementTestData(jdbcTemplate, data, buyerId);
    }

    @Test
    @DisplayName("[NFR-INT-02~04] 정산 합계 = 항목 합, 확정 정산에 같은 금액·지급일의 지급, 확정 상품에 항목 → 통과")
    void cleanPeriodPasses() {
        long pending = settlements.pendingSettlement(sellerA, START, END, 10_000);
        settlements.saleItem(sellerA, pending, "2025-06-03 10:00:00", 10_000);
        long confirmed = settlements.confirmedSettlement(sellerB, START, END, 20_000, "2025-06-11");
        settlements.saleItem(sellerB, confirmed, "2025-06-04 10:00:00", 20_000);

        assertThat(service.check(PERIOD).isClean()).isTrue();
    }

    @Test
    @DisplayName("[NFR-INT-04] 정산 금액(8,800)이 들어간 항목 합(17,600)과 다르면 그 정산을 잡는다")
    void amountMismatch() {
        long broken = settlements.pendingSettlement(sellerA, START, END, 10_000);
        settlements.saleItem(sellerA, broken, "2025-06-03 10:00:00", 20_000);

        SettlementConsistencyReport report = service.check(PERIOD);

        assertThat(report.amountMismatchSettlementIds()).containsExactly(broken);
        assertThat(report.itemMissingOrderItemIds()).isEmpty();
        assertThat(report.payoutMismatchSettlementIds()).isEmpty();
    }

    @Test
    @DisplayName("[NFR-INT-04] 항목이 하나도 없는 정산도 잡는다 (항목 합 0 ≠ 정산 금액)")
    void settlementWithoutItems() {
        long empty = settlements.pendingSettlement(sellerA, START, END, 10_000);

        assertThat(service.check(PERIOD).amountMismatchSettlementIds()).containsExactly(empty);
    }

    @Test
    @DisplayName("[NFR-INT-02] 이 기간에 구매 확정된 주문 상품에 판매 정산 항목이 없으면 잡는다. 다른 기간 것은 보지 않는다")
    void confirmedOrderItemWithoutSettlementItem() {
        long missing = settlements.confirmedOrderItemWithoutSettlementItem(sellerA, "2025-06-08 23:59:59", 10_000);
        settlements.confirmedOrderItemWithoutSettlementItem(sellerA, "2025-06-09 00:00:00", 10_000);   // 다음 기간

        SettlementConsistencyReport report = service.check(PERIOD);

        assertThat(report.itemMissingOrderItemIds()).containsExactly(missing);
        assertThat(report.isClean()).isFalse();
    }

    @Test
    @DisplayName("[NFR-INT-03] 확정 정산에 지급이 없거나 금액이 다르면, 확정 전 정산에 지급이 있으면 잡는다")
    void payoutMismatch() {
        long noPayout = settlements.confirmedSettlement(sellerA, START, END, 10_000, "2025-06-11");
        settlements.saleItem(sellerA, noPayout, "2025-06-03 10:00:00", 10_000);
        jdbcTemplate.update("DELETE FROM payout WHERE settlement_id = ?", noPayout);

        long wrongAmount = settlements.confirmedSettlement(sellerB, START, END, 10_000, "2025-06-11");
        settlements.saleItem(sellerB, wrongAmount, "2025-06-03 10:00:00", 10_000);
        jdbcTemplate.update("UPDATE payout SET amount = 1 WHERE settlement_id = ?", wrongAmount);

        SettlementConsistencyReport report = service.check(PERIOD);

        assertThat(report.payoutMismatchSettlementIds()).containsExactly(noPayout, wrongAmount);
        assertThat(report.amountMismatchSettlementIds()).isEmpty();
    }

    @Test
    @DisplayName("[NFR-INT-03, POL-17] 확정 전(PENDING) 정산에 지급이 있으면 잡는다")
    void payoutOnPendingSettlement() {
        long pending = settlements.pendingSettlement(sellerA, START, END, 10_000);
        settlements.saleItem(sellerA, pending, "2025-06-03 10:00:00", 10_000);
        jdbcTemplate.update("""
                INSERT INTO payout (settlement_id, seller_id, amount, payout_date, status, created_at, updated_at)
                VALUES (?, ?, 8800, '2025-06-11', 'READY', ?, ?)""", pending, sellerA, END, END);

        assertThat(service.check(PERIOD).payoutMismatchSettlementIds()).containsExactly(pending);
    }
}