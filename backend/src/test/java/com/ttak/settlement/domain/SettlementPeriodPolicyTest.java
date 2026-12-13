package com.ttak.settlement.domain;

import com.ttak.common.config.SettlementCycle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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


    // =================================================================
    // 실행 인자 periodStart로 기간 만들기 (#11 11-1)
    // =================================================================

    @Test
    @DisplayName("[POL-14] WEEKLY: 월요일로 시작하는 기간은 [월 00:00, 다음 월 00:00)")
    void weeklyPeriodStarting() {
        SettlementPeriod period = new SettlementPeriodPolicy(SettlementCycle.WEEKLY).periodStarting(LocalDate.of(2026, 12, 7));

        assertThat(period.start()).isEqualTo(LocalDateTime.of(2026, 12, 7, 0, 0));
        assertThat(period.end()).isEqualTo(LocalDateTime.of(2026, 12, 14, 0, 0));
    }

    @Test
    @DisplayName("[11-1] WEEKLY인데 월요일이 아닌 날을 넣으면 거부 (기간이 겹치는 정산을 막음)")
    void weeklyRejectsNonMonday() {
        assertThatThrownBy(() -> new SettlementPeriodPolicy(SettlementCycle.WEEKLY).periodStarting(LocalDate.of(2026, 12, 9)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[POL-15] DAILY: 아무 날이나 시작일, 기간은 하루")
    void dailyPeriodStarting() {
        SettlementPeriod period = new SettlementPeriodPolicy(SettlementCycle.DAILY).periodStarting(LocalDate.of(2026, 12, 9));

        assertThat(period.end()).isEqualTo(LocalDateTime.of(2026, 12, 10, 0, 0));
    }

    @Test
    @DisplayName("[POL-16] 스케줄러 인자: 월요일 02:00이면 지난주 월요일, DAILY면 어제")
    void previousPeriodStart() {
        LocalDateTime mondayTwoAm = LocalDateTime.of(2026, 12, 14, 2, 0);

        assertThat(new SettlementPeriodPolicy(SettlementCycle.WEEKLY).previousPeriodStart(mondayTwoAm))
                .isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(new SettlementPeriodPolicy(SettlementCycle.DAILY).previousPeriodStart(mondayTwoAm))
                .isEqualTo(LocalDate.of(2026, 12, 13));
    }

    @Test
    @DisplayName("[POL-18] WEEKLY 지급일: 기간이 끝난 주의 수요일. [12/7, 12/14) → 12/16")
    void weeklyPayoutDate() {
        SettlementPeriodPolicy policy = new SettlementPeriodPolicy(SettlementCycle.WEEKLY);

        assertThat(policy.payoutDateOf(policy.periodStarting(LocalDate.of(2026, 12, 7))))
                .isEqualTo(LocalDate.of(2026, 12, 16));
        // 해를 넘는 주: [12/28, 1/4) → 1/6
        assertThat(policy.payoutDateOf(policy.periodStarting(LocalDate.of(2026, 12, 28))))
                .isEqualTo(LocalDate.of(2027, 1, 6));
    }

    @Test
    @DisplayName("[POL-18, 11-2 결정] DAILY 지급일: 기간 끝 날짜 당일. [12/9, 12/10) → 12/10")
    void dailyPayoutDate() {
        SettlementPeriodPolicy policy = new SettlementPeriodPolicy(SettlementCycle.DAILY);

        assertThat(policy.payoutDateOf(policy.periodStarting(LocalDate.of(2026, 12, 9))))
                .isEqualTo(LocalDate.of(2026, 12, 10));
    }
}