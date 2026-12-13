package com.ttak.settlement.service;

import com.ttak.settlement.domain.SettlementConsistencyReport;
import com.ttak.settlement.domain.SettlementPeriod;
import com.ttak.settlement.mapper.SettlementConsistencyMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 정합성 점검 (requirements.md NFR-INT-02 ~ 04). 1차·2차 확정 배치가 끝날 때마다 그 기간을 점검한다 (11-4 결정).
 * 세 쿼리를 트랜잭션 하나에서 읽어, 같은 시점의 값을 비교한다 (REPEATABLE READ: 첫 읽기 시점의 스냅샷)
 */
@Service
@RequiredArgsConstructor
public class SettlementConsistencyService {

    /** 종류마다 로그에 남길 ID 수. 문제를 찾는 데는 앞부분이면 충분하고, 로그 한 줄이 너무 길어지지 않게 */
    static final int REPORT_LIMIT = 100;

    private final SettlementConsistencyMapper consistencyMapper;

    @Transactional(readOnly = true)
    public SettlementConsistencyReport check(SettlementPeriod period) {
        return new SettlementConsistencyReport(
                consistencyMapper.findAmountMismatchSettlementIds(period.start(), REPORT_LIMIT),
                consistencyMapper.findItemMissingOrderItemIds(period.start(), period.end(), REPORT_LIMIT),
                consistencyMapper.findPayoutMismatchSettlementIds(period.start(), REPORT_LIMIT));
    }
}