package com.ttak.payout.service;

import com.ttak.payout.domain.PayoutConsistencyReport;
import com.ttak.payout.mapper.PayoutConsistencyMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 지급 정합성 점검 (NFR-INT-03). 지급 배치가 끝날 때 그날(payoutDate 00:00 ~ 다음 날 00:00) 완료·성공한 것을 본다.
 * 세 쿼리를 트랜잭션 하나에서 읽어 같은 시점의 값을 비교한다
 */
@Service
@RequiredArgsConstructor
public class PayoutConsistencyService {

    static final int REPORT_LIMIT = 100;

    private final PayoutConsistencyMapper consistencyMapper;

    @Transactional(readOnly = true)
    public PayoutConsistencyReport check(LocalDate day) {
        LocalDateTime start = day.atStartOfDay();
        LocalDateTime end = day.plusDays(1).atStartOfDay();
        return new PayoutConsistencyReport(
                consistencyMapper.findPaidWithoutOneSuccess(start, end, REPORT_LIMIT),
                consistencyMapper.findSuccessNotPaid(start, end, REPORT_LIMIT),
                consistencyMapper.findSettlementNotPaid(start, end, REPORT_LIMIT));
    }
}