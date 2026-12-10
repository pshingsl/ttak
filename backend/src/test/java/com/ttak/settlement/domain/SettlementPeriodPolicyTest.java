package com.ttak.settlement.domain;

import com.ttak.common.config.SettlementCycle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/** 정산 기간의 시작 (POL-14, POL-15). 기간은 [시작, 끝)이라 경계 시각이 어느 쪽인지가 핵심이다 */
class SettlementPeriodPolicyTest {

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            "2026-12-07T00:00:00, 2026-12-07T00:00:00",   // 월요일 00:00:00은 그 주의 시작
            "2026-12-11T10:00:00, 2026-12-07T00:00:00",   // 금요일
            "2026-12-13T23:59:59, 2026-12-07T00:00:00",   // 일요일 23:59:59는 이번 주 (POL-15)
            "2026-12-14T00:00:00, 2026-12-14T00:00:00",   // 월요일 00:00:00은 다음 주 (POL-15)
            "2027-01-01T12:00:00, 2026-12-28T00:00:00"    // 해를 넘는 주
    })
    @DisplayName("[POL-15] WEEKLY: 월요일 00:00 시작. 일요일 23:59:59는 이번 주, 월요일 00:00:00은 다음 주")
    void weekly(LocalDateTime at, LocalDateTime expectedStart) {
        assertThat(new SettlementPeriodPolicy(SettlementCycle.WEEKLY).periodStartOf(at)).isEqualTo(expectedStart);
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            "2026-12-11T00:00:00, 2026-12-11T00:00:00",
            "2026-12-11T23:59:59, 2026-12-11T00:00:00",
            "2026-12-12T00:00:00, 2026-12-12T00:00:00"
    })
    @DisplayName("[POL-15] DAILY(개발용): 그날 00:00 시작, 23:59:59는 그날, 다음 날 00:00:00은 다음 날")
    void daily(LocalDateTime at, LocalDateTime expectedStart) {
        assertThat(new SettlementPeriodPolicy(SettlementCycle.DAILY).periodStartOf(at)).isEqualTo(expectedStart);
    }
}