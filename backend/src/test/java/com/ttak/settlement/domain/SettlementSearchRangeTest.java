package com.ttak.settlement.domain;

import com.ttak.common.exception.InvalidInputException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 정산 내역 검색 기간 (api.md 4.13, 11-3 결정) */
class SettlementSearchRangeTest {

    @Test
    @DisplayName("[11-3] 둘 다 없으면 전체")
    void bothMissingMeansAll() {
        assertThat(SettlementSearchRange.of(null, null)).isEqualTo(SettlementSearchRange.ALL);
        assertThat(SettlementSearchRange.ALL.start()).isNull();
    }

    @Test
    @DisplayName("[11-3] [from, to)를 00:00 시각으로. 딱 1년은 허용")
    void range() {
        SettlementSearchRange range = SettlementSearchRange.of(LocalDate.of(2025, 12, 1), LocalDate.of(2026, 12, 1));

        assertThat(range.start()).isEqualTo(LocalDateTime.of(2025, 12, 1, 0, 0));
        assertThat(range.end()).isEqualTo(LocalDateTime.of(2026, 12, 1, 0, 0));
    }

    @Test
    @DisplayName("[11-3] 한쪽만 있거나, from >= to거나, 1년을 넘으면 400(INVALID_INPUT)")
    void rejects() {
        LocalDate dec1 = LocalDate.of(2026, 12, 1);

        assertThatThrownBy(() -> SettlementSearchRange.of(dec1, null)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> SettlementSearchRange.of(null, dec1)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> SettlementSearchRange.of(dec1, dec1)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> SettlementSearchRange.of(dec1, dec1.minusDays(1))).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> SettlementSearchRange.of(dec1, dec1.plusYears(1).plusDays(1)))
                .isInstanceOf(InvalidInputException.class);
    }
}