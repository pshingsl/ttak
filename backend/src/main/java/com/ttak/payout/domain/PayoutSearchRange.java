package com.ttak.payout.domain;

import com.ttak.common.exception.InvalidInputException;

import java.time.LocalDate;

/**
 * 관리자 지급 목록의 지급일 범위 (api.md 4.16, #12 12-5). 지급일(payout_date)이 [from, to) 안인 지급을 찾는다.
 * 규칙은 정산 검색 기간(SettlementSearchRange)과 같다:
 *  - 둘 다 없으면 전체
 *  - 하나만 있으면 400 (한쪽만 열린 기간은 화면 실수일 가능성이 크다)
 *  - from이 to보다 앞이어야 하고, 길이는 최대 1년 (conventions.md 입력값 범위)
 *
 * @param from null이면 제한 없음 (to도 null)
 */
public record PayoutSearchRange(LocalDate from, LocalDate to) {

    public static final PayoutSearchRange ALL = new PayoutSearchRange(null, null);

    /** 조회 기간 최대 길이 (conventions.md 입력값 범위: 조회 기간 최대 1년) */
    static final int MAX_YEARS = 1;

    public static PayoutSearchRange of(LocalDate from, LocalDate to) {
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
        return new PayoutSearchRange(from, to);
    }
}