package com.ttak.payout.domain;

import com.ttak.common.exception.InvalidInputException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 관리자 지급 목록의 지급일 범위 (api.md 4.16, #12 12-5). 규칙은 정산 검색 기간과 같다 */
class PayoutSearchRangeTest {

    @Test
    @DisplayName("[12-5] 둘 다 없으면 전체")
    void bothMissingMeansAll() {
        assertThat(PayoutSearchRange.of(null, null)).isEqualTo(PayoutSearchRange.ALL);
        assertThat(PayoutSearchRange.ALL.from()).isNull();
    }

    @Test
    @DisplayName("[12-5] [from, to) 그대로. 딱 1년은 허용")
    void range() {
        PayoutSearchRange range = PayoutSearchRange.of(LocalDate.of(2025, 12, 1), LocalDate.of(2026, 12, 1));

        assertThat(range.from()).isEqualTo(LocalDate.of(2025, 12, 1));
        assertThat(range.to()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    @DisplayName("[12-5] 한쪽만 있거나, from >= to거나, 1년을 넘으면 400(INVALID_INPUT)")
    void rejects() {
        LocalDate dec1 = LocalDate.of(2026, 12, 1);

        assertThatThrownBy(() -> PayoutSearchRange.of(dec1, null)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> PayoutSearchRange.of(null, dec1)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> PayoutSearchRange.of(dec1, dec1)).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> PayoutSearchRange.of(dec1, dec1.minusDays(1))).isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> PayoutSearchRange.of(dec1, dec1.plusYears(1).plusDays(1)))
                .isInstanceOf(InvalidInputException.class);
    }
}