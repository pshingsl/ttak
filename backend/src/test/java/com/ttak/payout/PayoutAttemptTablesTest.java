package com.ttak.payout;

import com.ttak.IntegrationTest;
import com.ttak.order.OrderTestData;
import com.ttak.settlement.SettlementTestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V11 마이그레이션(payout_attempt)의 DB 제약. 핵심: 지급 하나에 성공한 시도는 하나뿐 (NFR-INT-03의 마지막 방어선).
 * 지급은 SettlementTestData.confirmedSettlement가 만든 READY 지급을 쓴다.
 */
@IntegrationTest
@Transactional
class PayoutAttemptTablesTest {

    private static final String AT = "2026-12-16 10:00:00";

    @Autowired private JdbcTemplate jdbcTemplate;

    private long payoutId;

    @BeforeEach
    void setUp() {
        OrderTestData data = new OrderTestData(jdbcTemplate);
        long buyerId = data.member("pav11buyer01");
        long sellerId = data.seller("pav11seller01", "9191919101");
        long settlementId = new SettlementTestData(jdbcTemplate, data, buyerId)
                .confirmedSettlement(sellerId, "2026-12-07 00:00:00", "2026-12-14 00:00:00", 10_000, "2026-12-16");
        payoutId = jdbcTemplate.queryForObject("SELECT payout_id FROM payout WHERE settlement_id = ?",
                Long.class, settlementId);
    }

    @Test
    @DisplayName("[T-60~T-63] 상태별로 맞는 결과 칸이면 저장된다. 성공 시도의 success_payout_id = payout_id")
    void validAttempts() {
        assertThatNoException().isThrownBy(() -> {
            insert(1, "FAILED", "INVALID_ACCOUNT", null, AT);
            insert(2, "DEFERRED", "MAINTENANCE", null, AT);
            insert(3, "UNKNOWN", null, null, null);
            insert(4, "SUCCEEDED", null, "MB-1", AT);
        });
        assertThat(jdbcTemplate.queryForObject(
                "SELECT success_payout_id FROM payout_attempt WHERE payout_id = ? AND attempt_no = 4", Long.class, payoutId))
                .isEqualTo(payoutId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT success_payout_id FROM payout_attempt WHERE payout_id = ? AND attempt_no = 1", Long.class, payoutId))
                .isNull();
    }

    @Test
    @DisplayName("[NFR-INT-03] 지급 하나에 성공한 시도가 둘이면 막힌다 (중복 송금 기록의 마지막 방어선)")
    void onlyOneSuccessPerPayout() {
        insert(1, "SUCCEEDED", null, "MB-1", AT);

        assertThatThrownBy(() -> insert(2, "SUCCEEDED", null, "MB-2", AT))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_payout_attempt_success");
    }

    @Test
    @DisplayName("[POL-20] 같은 지급의 같은 시도 번호, 같은 멱등 키는 하나뿐")
    void uniqueAttemptNo() {
        insert(1, "FAILED", "INVALID_ACCOUNT", null, AT);

        assertThatThrownBy(() -> insert(1, "FAILED", "INVALID_ACCOUNT", null, AT))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    @DisplayName("[POL-20] 멱등 키가 지급ID-시도번호가 아니면 막힌다")
    void keyFormat() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO payout_attempt (payout_id, attempt_no, idempotency_key, status, requested_at)
                VALUES (?, 1, 'abc', 'REQUESTED', ?)""", payoutId, AT))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_payout_attempt_key");
    }

    @Test
    @DisplayName("[T-61~T-63] 상태와 결과 칸이 안 맞으면 막힌다: 성공인데 거래 ID 없음, 실패인데 코드 없음, 모름인데 응답 시각 있음")
    void resultColumnsMatchStatus() {
        assertResultRejected(1, "SUCCEEDED", null, null, AT);
        assertResultRejected(2, "FAILED", null, null, AT);
        assertResultRejected(3, "DEFERRED", "MAINTENANCE", null, null);
        assertResultRejected(4, "UNKNOWN", null, null, AT);
        assertResultRejected(5, "REQUESTED", null, "MB-1", null);
    }

    @Test
    @DisplayName("[ck_payout_attempt_status, ck_payout_attempt_no] 없는 상태, 0번 시도는 막힌다")
    void statusAndNumber() {
        // 없는 상태는 결과 칸 CHECK에도 걸려서, MySQL이 어느 CHECK 이름을 먼저 알려줄지는 정하지 않는다
        assertThatThrownBy(() -> insert(1, "DONE", null, null, null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_payout_attempt_");
        assertThatThrownBy(() -> insert(0, "REQUESTED", null, null, null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_payout_attempt_no");
    }

    // =================================================================

    private void assertResultRejected(int no, String status, String code, String txId, String respondedAt) {
        assertThatThrownBy(() -> insert(no, status, code, txId, respondedAt))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_payout_attempt_result");
    }

    private void insert(int attemptNo, String status, String code, String txId, String respondedAt) {
        jdbcTemplate.update("""
                INSERT INTO payout_attempt (payout_id, attempt_no, idempotency_key, status, bank_response_code,
                    bank_transaction_id, requested_at, responded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
                payoutId, attemptNo, payoutId + "-" + attemptNo, status, code, txId, AT, respondedAt);
    }
}