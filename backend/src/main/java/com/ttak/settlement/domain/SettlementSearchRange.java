package com.ttak.settlement.domain;

import com.ttak.common.exception.InvalidInputException;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 정산 내역 검색 기간 (api.md 4.13, 11-3 결정). 정산 기간 시작일(period_start)이 [from, to) 안인 정산을 찾는다.
 *  - 둘 다 없으면 전체 (판매자 정산은 1년에 52건 정도라 가볍다)
 *  - 하나만 있으면 400 (한쪽만 열린 기간은 화면 실수일 가능성이 크다)
 *  - from이 to보다 앞이어야 하고, 길이는 최대 1년 (conventions.md "입력값 범위")
 *
 * @param start null이면 제한 없음 (end도 null)
 */
public record SettlementSearchRange(LocalDateTime start, LocalDateTime end) {

    public static final SettlementSearchRange ALL = new SettlementSearchRange(null, null);

    /** 조회 기간 최대 길이 (conventions.md 입력값 범위: 조회 기간 최대 1년) */
    static final int MAX_YEARS = 1;

    public static SettlementSearchRange of(LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return ALL;
        }
        if (from == null) {
            throw new InvalidInputException("from", "to와 함께 보내야 합니다");
        }
        if (to == null) {
            throw new InvalidInputException("to", "from과 함께 보내야 합니다");
        }
        if (!from.isBefore(to)) {
            throw new InvalidInputException("to", "from보다 뒤 날짜여야 합니다");
        }
        if (to.isAfter(from.plusYears(MAX_YEARS))) {
            throw new InvalidInputException("to", "조회 기간은 최대 1년입니다");
        }
        return new SettlementSearchRange(from.atStartOfDay(), to.atStartOfDay());
    }
}