package com.ttak.admin;

import com.ttak.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V6 마이그레이션(fee_rate)의 초기 요율과 DB 제약 */
@IntegrationTest
@Transactional
class FeeRateTablesTest {

    private static final String NOW = "2026-12-09 10:00:00";
    private static final String FUTURE = "2027-01-01 00:00:00";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long adminId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO admin (login_id, password_hash, name, created_at)
                VALUES ('feerateadmin01', '$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012', '요율관리자', ?)
                """, NOW);
        adminId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Test
    @DisplayName("[POL-03] 초기 요율 3개: 의류 1200, 식품 800, 기타 1000. 등록한 관리자는 없다(NULL)")
    void initialRates() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT category_id, rate_bps, created_by FROM fee_rate
                WHERE created_by IS NULL ORDER BY category_id
                """);

        assertThat(rows).extracting(r -> ((Number) r.get("rate_bps")).intValue()).containsExactly(1200, 800, 1000);
    }

    @Test
    @DisplayName("[8-1 결정] 관리자 없이 미래 시작 요율은 넣을 수 없다 (ck_fee_rate_created_by)")
    void appRateRequiresAdmin() {
        assertCheckFails(() -> insert(1, 1000, FUTURE, "ACTIVE", null), "ck_fee_rate_created_by");
        assertThatNoException().isThrownBy(() -> insert(1, 1000, FUTURE, "ACTIVE", adminId));
    }

    @Test
    @DisplayName("[POL-03] 0bps, 10001bps는 DB가 거부한다 (ck_fee_rate_bps). 정책 상한 30%는 앱이 검사")
    void bpsSanityRange() {
        assertCheckFails(() -> insert(1, 0, FUTURE, "ACTIVE", adminId), "ck_fee_rate_bps");
        assertCheckFails(() -> insert(1, 10001, FUTURE, "ACTIVE", adminId), "ck_fee_rate_bps");
    }

    @Test
    @DisplayName("[POL-03] 같은 카테고리·같은 시작의 ACTIVE 요율은 하나뿐 (uk_fee_rate_active)")
    void duplicateActiveStartIsRejected() {
        insert(1, 1000, FUTURE, "ACTIVE", adminId);

        assertThatThrownBy(() -> insert(1, 900, FUTURE, "ACTIVE", adminId))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_fee_rate_active");
    }

    @Test
    @DisplayName("[FR-ADM-06] 취소된 요율과 같은 시작일로는 다시 등록할 수 있다 (8%를 80%로 잘못 입력 → 취소 → 재등록)")
    void canceledStartCanBeReused() {
        long wrongId = insert(1, 8000, FUTURE, "ACTIVE", adminId);
        jdbcTemplate.update("""
                UPDATE fee_rate SET status = 'CANCELED', canceled_by = ?, canceled_at = ? WHERE fee_rate_id = ?
                """, adminId, NOW, wrongId);

        assertThatNoException().isThrownBy(() -> insert(1, 800, FUTURE, "ACTIVE", adminId));
    }

    @Test
    @DisplayName("[ERD fee_rate] 취소 상태면 취소 기록이 있어야 한다 (ck_fee_rate_canceled)")
    void canceledRequiresRecord() {
        long id = insert(1, 1000, FUTURE, "ACTIVE", adminId);

        assertCheckFails(() -> jdbcTemplate.update(
                "UPDATE fee_rate SET status = 'CANCELED' WHERE fee_rate_id = ?", id), "ck_fee_rate_canceled");
    }

    private long insert(long categoryId, int bps, String validFrom, String status, Long createdBy) {
        jdbcTemplate.update("""
                INSERT INTO fee_rate (category_id, rate_bps, valid_from, status, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, categoryId, bps, validFrom, status, createdBy, NOW);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private static void assertCheckFails(Runnable action, String constraintName) {
        assertThatThrownBy(action::run)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining(constraintName);
    }
}