package com.ttak.settlement.service;

import com.ttak.ConcurrentCalls;
import com.ttak.IntegrationTest;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.settlement.SettlementTestData;
import com.ttak.settlement.domain.SettlementPeriod;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 정산 1차·2차 확정을 같은 판매자·기간에 동시에 처리할 때 (스케줄러 실행과 관리자 수동 실행이 겹치는 경우, 11-2 약점 5).
 * 기대: 한 번만 처리되고 나머지는 "이미 처리됨"으로 끝난다. 교착이나 잠금 대기 시간 초과가 없다.
 *
 * 서비스 메서드를 스레드 5개에서 동시에 부른다 (ConcurrentCalls). 각 스레드가 자기 트랜잭션에서 실제로 커밋해야 해서
 * @Transactional 없이, 끝나면 만든 데이터를 지운다. 기간은 다른 테스트가 쓰지 않는 2026-10-19 주.
 */
@IntegrationTest
class SettlementConfirmConcurrencyTest {

    private static final int THREADS = 5;
    private static final SettlementPeriod PERIOD = new SettlementPeriod(
            LocalDateTime.of(2026, 10, 19, 0, 0), LocalDateTime.of(2026, 10, 26, 0, 0));

    @Autowired private SettlementFirstConfirmService firstConfirmService;
    @Autowired private SettlementSecondConfirmService secondConfirmService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestClock clock;

    private SettlementTestData settlements;
    private long buyerId;
    private long sellerId;

    @BeforeEach
    void setUp() {
        clock.reset("2026-10-26T02:00:00");
        OrderTestData data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("stccbuyer01");
        sellerId = data.seller("stccseller01", "9898989821");
        settlements = new SettlementTestData(jdbcTemplate, data, buyerId);
        settlements.account(sellerId);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM payout WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM settlement_item WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM settlement WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM order_item WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller_order WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM product WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller_account WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM payment WHERE member_id = ?", buyerId);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?)", "stccbuyer01", "stccseller01");
    }

    @Test
    @DisplayName("[NFR-INT-01] 1차 확정 동시 5번: 정산은 하나, 항목은 모두 그 정산에. 나머지는 NOTHING·ALREADY_EXISTS")
    void firstConfirmOnce() throws Exception {
        settlements.saleItem(sellerId, null, "2026-10-20 10:00:00", 10_000);
        settlements.saleItem(sellerId, null, "2026-10-21 10:00:00", 20_000);
        List<String> results = Collections.synchronizedList(new ArrayList<>());

        List<String> outcomes = ConcurrentCalls.run(THREADS,
                i -> () -> results.add(firstConfirmService.confirmSeller(sellerId, PERIOD).name()));

        assertThat(outcomes).containsOnly(ConcurrentCalls.OK);   // 교착·잠금 시간 초과 없음
        assertThat(results).filteredOn("CREATED"::equals).hasSize(1);
        assertThat(results).filteredOn(r -> !"CREATED".equals(r)).allMatch(r -> r.equals("NOTHING") || r.equals("ALREADY_EXISTS"));
        assertThat(count("SELECT COUNT(*) FROM settlement WHERE seller_id = ?")).isEqualTo(1);
        assertThat(count("""
                SELECT COUNT(*) FROM settlement_item si JOIN settlement s ON s.settlement_id = si.settlement_id
                WHERE si.seller_id = ? AND si.status = 'SETTLED'""")).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("SELECT payout_amount FROM settlement WHERE seller_id = ?",
                Long.class, sellerId)).isEqualTo(26_400L);
    }

    @Test
    @DisplayName("[T-41, T-50] 2차 확정 동시 5번: CONFIRMED는 한 번, 지급 대기도 하나. 나머지는 NOT_PENDING")
    void secondConfirmOnce() throws Exception {
        long settlementId = settlements.pendingSettlement(sellerId, "2026-10-19 00:00:00", "2026-10-26 00:00:00",
                10_000);
        settlements.saleItem(sellerId, settlementId, "2026-10-20 10:00:00", 10_000);
        clock.reset("2026-10-27T02:00:00");
        List<String> results = Collections.synchronizedList(new ArrayList<>());

        List<String> outcomes = ConcurrentCalls.run(THREADS,
                i -> () -> results.add(secondConfirmService.confirmSeller(sellerId, PERIOD).name()));

        assertThat(outcomes).containsOnly(ConcurrentCalls.OK);
        assertThat(results).filteredOn("CONFIRMED"::equals).hasSize(1);
        assertThat(results).filteredOn("NOT_PENDING"::equals).hasSize(THREADS - 1);
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = ?")).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM settlement WHERE settlement_id = ?",
                String.class, settlementId)).isEqualTo("CONFIRMED");
    }

    private int count(String sql) {
        return jdbcTemplate.queryForObject(sql, Integer.class, sellerId);
    }
}