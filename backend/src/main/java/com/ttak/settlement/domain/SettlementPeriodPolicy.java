package com.ttak.settlement.domain;

import com.ttak.common.config.SettlementCycle;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Objects;

/**
 * 정산 기간 규칙 (POL-14, POL-15). 기간은 [시작, 끝)이다.
 *  - WEEKLY: 월요일 00:00 ~ 다음 월요일 00:00. 일요일 23:59:59는 이번 주, 월요일 00:00:00은 다음 주
 *  - DAILY : 00:00 ~ 다음 날 00:00 (개발 중 결과를 빨리 보려고만 쓴다. 운영 중에는 바꾸지 않는다, POL-15)
 *
 * 주기는 설정값(ttak.policy.settlement-cycle)에서 받는다. common.config.SettlementCycle은 Spring 없는 Enum이라 도메인이 써도 된다.
 * #11 정산 생성에서 기간의 끝(periodEndOf)도 이 클래스에 더한다.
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
}