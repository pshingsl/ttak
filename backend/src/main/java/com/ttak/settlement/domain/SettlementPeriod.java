package com.ttak.settlement.domain;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 정산 기간 [시작, 끝) (POL-14). 끝은 포함하지 않는다: 월요일 00:00:00은 다음 기간이다.
 * 1차 확정의 마감 시각 = end (POL-16: "구매 확정 시각이 이번 마감 시각 이전")
 */
public record SettlementPeriod(LocalDateTime start, LocalDateTime end) {

    public SettlementPeriod {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(end, "end");
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("정산 기간의 끝은 시작보다 뒤여야 합니다: " + start + " ~ " + end);
        }
    }
}