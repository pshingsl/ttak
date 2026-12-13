package com.ttak.settlement.domain;

import com.ttak.common.config.SettlementCycle;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Objects;

/**
 * 정산 기간 규칙 (POL-14, POL-15). 기간은 [시작, 끝)이다.
 *  - WEEKLY: 월요일 00:00 ~ 다음 월요일 00:00. 일요일 23:59:59는 이번 주, 월요일 00:00:00은 다음 주
 *  - DAILY : 00:00 ~ 다음 날 00:00 (개발 중 결과를 빨리 보려고만 쓴다. 운영 중에는 바꾸지 않는다, POL-15)
 *
 * 주기는 설정값(ttak.policy.settlement-cycle)에서 받는다. common.config.SettlementCycle은 Spring 없는 Enum이라 도메인이 써도 된다.
 * 정산 배치(#11)는 실행 인자 periodStart로 기간을 만든다 (periodStarting).로 바꾸기
 */
public record SettlementPeriodPolicy(SettlementCycle cycle) {

    public SettlementPeriodPolicy {
        Objects.requireNonNull(cycle, "cycle");
    }

    /**
     * 이 시각이 속한 정산 기간의 시작. 정산 항목의 origin_period_start (POL-14 "원래 속한 기간")
     * 예 (WEEKLY): 2026-12-11(금) 10:00 → 2026-12-07(월) 00:00, 2026-12-14(월) 00:00:00 → 2026-12-14 00:00
     */
    public LocalDateTime periodStartOf(LocalDateTime at) {
        Objects.requireNonNull(at, "at");
        return switch (cycle) {
            case DAILY -> at.toLocalDate().atStartOfDay();
            // previousOrSame(MONDAY): 그날이 월요일이면 그날, 아니면 바로 앞 월요일
            case WEEKLY -> at.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
        };
    }


    /**
     * 실행 인자 periodStart로 시작하는 정산 기간 (정산 1차·2차 확정 배치).
     * periodStart가 기간의 시작일이 아니면 IllegalArgumentException (WEEKLY인데 수요일을 넣으면 기간이 겹치는 정산이 생김)
     * 예 (WEEKLY): 2026-12-07(월) → [2026-12-07 00:00, 2026-12-14 00:00)
     */
    public SettlementPeriod periodStarting(LocalDate periodStart) {
        Objects.requireNonNull(periodStart, "periodStart");
        LocalDateTime start = periodStart.atStartOfDay();
        if (!periodStartOf(start).equals(start)) {
            throw new IllegalArgumentException("정산 기간의 시작일이 아닙니다 (" + cycle + "): " + periodStart);
        }
        LocalDateTime end = switch (cycle) {
            case DAILY -> start.plusDays(1);
            case WEEKLY -> start.plusWeeks(1);
        };
        return new SettlementPeriod(start, end);
    }

    /**
     * 지급일 (POL-18, 11-2 결정).
     *  - WEEKLY: 정산 기간이 끝난 주의 수요일. 기간 끝은 다음 월요일 00:00이라 그 주 수요일 = 끝 날짜 + 2일
     *    예: [12/7, 12/14) → 12/16(수)
     *  - DAILY : 기간 끝 날짜 당일 (개발용으로 결과를 빨리 보려고, POL-15). 예: [12/9, 12/10) → 12/10
     * 공휴일이면 다음 영업일로 미루는 규칙(관리자 공휴일 등록)은 P3. WEEKLY 수요일은 주말이 될 수 없다
     */
    public LocalDate payoutDateOf(SettlementPeriod period) {
        LocalDate endDate = period.end().toLocalDate();
        return switch (cycle) {
            case DAILY -> endDate;
            case WEEKLY -> endDate.with(TemporalAdjusters.nextOrSame(DayOfWeek.WEDNESDAY));
        };
    }

    /**
     * 지금 시각 기준 "바로 앞 기간"의 시작일. 스케줄러가 실행 인자를 만들 때 쓴다 (Job은 지금을 구하지 않는다, POL-28).
     * 예 (WEEKLY): 2026-12-14(월) 02:00 → 2026-12-07 (지난주 월요일)
     */
    public LocalDate previousPeriodStart(LocalDateTime now) {
        LocalDate currentStart = periodStartOf(now).toLocalDate();
        return switch (cycle) {
            case DAILY -> currentStart.minusDays(1);
            case WEEKLY -> currentStart.minusWeeks(1);
        };
    }
}