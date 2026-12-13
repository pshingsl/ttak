package com.ttak.settlement.service;

import com.ttak.IntegrationTest;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.settlement.SettlementTestData;
import com.ttak.settlement.domain.SettlementPeriod;
import com.ttak.settlement.mapper.SettlementItemMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.reset;

/**
 * 판매자 한 명 처리 중간에 실패하면 그 판매자의 변경이 모두 되돌려지는지 (서비스 트랜잭션 단위, 11-1 약점 2)
 * + 확정된 정산은 다시 처리해도 바뀌지 않는지 (NFR-INT-07).
 *
 * [@MockitoSpyBean SettlementItemMapper] 1차 확정의 "항목 상태 바꾸기"가 0행을 돌려주게 해서 정산 저장 뒤에 실패시킨다.
 * MyBatis 매퍼는 JDK 프록시인데, Spring의 MockitoSpyBean은 이런 빈을 감싸서 진짜 메서드로 넘겨 준다.
 * 스파이 때문에 이 클래스는 Spring 설정이 따로 뜬다 (조금 느림).
 *
 * 되돌림을 보려면 실제 커밋 여부를 봐야 해서 @Transactional 없이, 끝나면 지운다. 기간은 다른 테스트가 쓰지 않는 2026-10-26 주.
 */
@IntegrationTest
class SettlementConfirmRollbackTest {

    private static final SettlementPeriod PERIOD = new SettlementPeriod(
            LocalDateTime.of(2026, 10, 26, 0, 0), LocalDateTime.of(2026, 11, 2, 0, 0));

    @Autowired private SettlementFirstConfirmService firstConfirmService;
    @Autowired private SettlementSecondConfirmService secondConfirmService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestClock clock;
    @MockitoSpyBean private SettlementItemMapper settlementItemMapper;

    private SettlementTestData settlements;
    private long buyerId;
    private long sellerId;

    @BeforeEach
    void setUp() {
        clock.reset("2026-11-02T02:00:00");
        OrderTestData data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("stcrbuyer01");
        sellerId = data.seller("stcrseller01", "9898989831");
        settlements = new SettlementTestData(jdbcTemplate, data, buyerId);
        settlements.account(sellerId);
    }

    @AfterEach
    void cleanUp() {
        reset(settlementItemMapper);
        jdbcTemplate.update("DELETE FROM payout WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM settlement_item WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM settlement WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM order_item WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller_order WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM product WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller_account WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM payment WHERE member_id = ?", buyerId);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?)", "stcrbuyer01", "stcrseller01");
    }

    @Test
    @DisplayName("[T-40] 1차 확정이 정산 저장 뒤 항목 연결에서 실패하면, 저장한 정산도 되돌려지고 항목은 정산 대기 그대로")
    void firstConfirmRollsBackSettlement() {
        long item = settlements.saleItem(sellerId, null, "2026-10-27 10:00:00", 10_000);
        doReturn(0).when(settlementItemMapper).assignToSettlement(anyList(), anyLong(), any());

        assertThatThrownBy(() -> firstConfirmService.confirmSeller(sellerId, PERIOD))
                .isInstanceOf(IllegalStateException.class);

        assertThat(count("SELECT COUNT(*) FROM settlement WHERE seller_id = ?")).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM settlement_item WHERE settlement_item_id = ?",
                String.class, item)).isEqualTo("PAYABLE");

        reset(settlementItemMapper);   // 원인이 고쳐지면 같은 판매자를 다시 처리할 수 있다
        assertThat(firstConfirmService.confirmSeller(sellerId, PERIOD))
                .isEqualTo(SettlementFirstConfirmService.Result.CREATED);
    }

    @Test
    @DisplayName("[T-41, T-50] 2차 확정이 지급 대기 저장에서 실패하면, 정산의 CONFIRMED·계좌 고정도 되돌려진다")
    void secondConfirmRollsBackWhenPayoutFails() {
        long settlementId = settlements.pendingSettlement(sellerId, "2026-10-26 00:00:00", "2026-11-02 00:00:00",
                10_000);
        settlements.saleItem(sellerId, settlementId, "2026-10-27 10:00:00", 10_000);
        // 같은 정산의 지급을 미리 넣어 두면 지급 대기 저장이 uk_payout_settlement에 걸린다 (실제 데이터로 만든 실패)
        jdbcTemplate.update("""
                INSERT INTO payout (settlement_id, seller_id, amount, payout_date, status, created_at, updated_at)
                VALUES (?, ?, 8800, '2026-11-04', 'READY', '2026-11-02 03:00:00', '2026-11-02 03:00:00')""",
                settlementId, sellerId);
        clock.reset("2026-11-03T02:00:00");

        assertThatThrownBy(() -> secondConfirmService.confirmSeller(sellerId, PERIOD))
                .isInstanceOf(DuplicateKeyException.class);

        Map<String, Object> settlement = jdbcTemplate.queryForMap("""
                SELECT status, bank_code, account_number_enc, payout_date, second_confirmed_at
                FROM settlement WHERE settlement_id = ?""", settlementId);
        assertThat(settlement.get("status")).isEqualTo("PENDING");
        assertThat(settlement.get("bank_code")).isNull();
        assertThat(settlement.get("account_number_enc")).isNull();
        assertThat(settlement.get("payout_date")).isNull();
        assertThat(settlement.get("second_confirmed_at")).isNull();
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = ?")).isEqualTo(1);   // 미리 넣은 것만
    }

    @Test
    @DisplayName("[NFR-INT-07] 확정(CONFIRMED)된 정산은 2차 확정을 다시 불러도 계좌·확정 시각·지급이 바뀌지 않는다")
    void confirmedSettlementIsNotChanged() {
        long settlementId = settlements.pendingSettlement(sellerId, "2026-10-26 00:00:00", "2026-11-02 00:00:00",
                10_000);
        settlements.saleItem(sellerId, settlementId, "2026-10-27 10:00:00", 10_000);
        clock.reset("2026-11-03T02:00:00");
        secondConfirmService.confirmSeller(sellerId, PERIOD);
        Map<String, Object> before = jdbcTemplate.queryForMap(
                "SELECT status, second_confirmed_at, updated_at FROM settlement WHERE settlement_id = ?", settlementId);

        // 계좌를 바꾸고(새 계좌) 하루 뒤 다시 불러도
        jdbcTemplate.update("UPDATE seller_account SET active_flag = NULL WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("""
                INSERT INTO seller_account (seller_id, bank_code, account_number_enc, account_number_masked,
                    account_holder, active_flag, created_at)
                VALUES (?, '088', ?, '111-***-***111', '새예금주', 1, '2026-11-03 12:00:00')""", sellerId, new byte[31]);
        clock.reset("2026-11-04T02:00:00");

        assertThat(secondConfirmService.confirmSeller(sellerId, PERIOD))
                .isEqualTo(SettlementSecondConfirmService.Result.NOT_PENDING);
        assertThat(jdbcTemplate.queryForMap(
                "SELECT status, second_confirmed_at, updated_at FROM settlement WHERE settlement_id = ?", settlementId))
                .isEqualTo(before);
        assertThat(jdbcTemplate.queryForObject("SELECT bank_code FROM settlement WHERE settlement_id = ?",
                String.class, settlementId)).isEqualTo("004");
        assertThat(count("SELECT COUNT(*) FROM payout WHERE seller_id = ?")).isEqualTo(1);
    }

    private int count(String sql) {
        return jdbcTemplate.queryForObject(sql, Integer.class, sellerId);
    }
}