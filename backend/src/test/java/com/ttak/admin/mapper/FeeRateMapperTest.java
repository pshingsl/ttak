package com.ttak.admin.mapper;

import com.ttak.IntegrationTest;
import com.ttak.common.money.FeeRate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 주문 시점 요율 찾기 (POL-05, ERD "주문 시점 요율 찾기"). 이 SQL이 틀리면 모든 주문의 수수료가 틀린다.
 * 의류(1)에 초기 1200(2026-01-01부터)이 있다. 여기에 미래 요율을 더해 경계를 본다.
 */
@IntegrationTest
@Transactional
class FeeRateMapperTest {

    private static final LocalDateTime START_2027 = LocalDateTime.of(2027, 1, 1, 0, 0, 0);

    @Autowired private FeeRateMapper feeRateMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    private long adminId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO admin (login_id, password_hash, name, created_at)
                VALUES ('feeratemapper01', '$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012', '요율관리자', '2026-12-09 10:00:00')
                """);
        adminId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        // 의류: 2027-01-01부터 10%
        insertRate(1, 1000, START_2027, "ACTIVE");
    }

    @Test
    @DisplayName("[POL-05] 지금은 초기 요율(12%)이다")
    void initialRateNow() {
        assertThat(rateAt(1, LocalDateTime.of(2026, 12, 9, 10, 0))).isEqualTo(1200);
    }

    @Test
    @DisplayName("[POL-03] 시작 1초 전은 이전 요율, 시작 시각 정각부터 새 요율 ([시작, 끝))")
    void boundaryIsInclusiveStart() {
        assertThat(rateAt(1, START_2027.minusSeconds(1))).isEqualTo(1200);
        assertThat(rateAt(1, START_2027)).isEqualTo(1000);
    }

    @Test
    @DisplayName("[FR-ADM-06] 취소된 요율은 시작 시각이 지나도 적용되지 않는다 (status 조건)")
    void canceledRateIsIgnored() {
        LocalDateTime start2028 = LocalDateTime.of(2028, 1, 1, 0, 0);
        long canceled = insertRate(1, 2900, start2028, "ACTIVE");
        jdbcTemplate.update("""
                UPDATE fee_rate SET status = 'CANCELED', canceled_by = ?, canceled_at = '2026-12-09 11:00:00'
                WHERE fee_rate_id = ?
                """, adminId, canceled);

        assertThat(rateAt(1, start2028.plusDays(1))).isEqualTo(1000);   // 2027년 요율이 계속
    }

    @Test
    @DisplayName("[POL-03] 다른 카테고리의 요율에 영향받지 않는다 (식품은 8% 그대로)")
    void categoriesAreIndependent() {
        assertThat(rateAt(2, START_2027.plusDays(1))).isEqualTo(800);
    }

    @Test
    @DisplayName("[9-0] 요율이 없는 카테고리(또는 첫 요율 시작 전)는 빈 값")
    void noRateIsEmpty() {
        assertThat(feeRateMapper.findRateAt(999L, START_2027)).isEmpty();
        assertThat(feeRateMapper.findRateAt(1L, LocalDateTime.of(2025, 12, 31, 23, 59, 59))).isEmpty();
    }

    private int rateAt(long categoryId, LocalDateTime at) {
        return feeRateMapper.findRateAt(categoryId, at).map(FeeRate::basisPoints).orElseThrow();
    }

    private long insertRate(long categoryId, int bps, LocalDateTime validFrom, String status) {
        jdbcTemplate.update("""
                INSERT INTO fee_rate (category_id, rate_bps, valid_from, status, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, '2026-12-09 10:00:00')
                """, categoryId, bps, validFrom, status, adminId);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}