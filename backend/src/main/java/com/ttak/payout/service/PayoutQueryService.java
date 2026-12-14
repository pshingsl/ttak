package com.ttak.payout.service;

import com.ttak.payout.mapper.PayoutMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** 지급 조회 (배치 대상, 정산 요약의 다음 지급일) */
@Service
@RequiredArgsConstructor
public class PayoutQueryService {

    private final PayoutMapper payoutMapper;

    /**
     * 지급 배치 대상: 지급일이 payoutDate 이전(포함)이고 지급 대기·진행 중인 지급을 afterPayoutId 다음부터 limit개.
     * 지난 지급일의 것도 포함한다 (11-2 약점 ②: 2차 확정이 늦어 지급일이 이미 지난 지급)
     */
    @Transactional(readOnly = true)
    public List<Long> findDuePayoutIds(LocalDate payoutDate, long afterPayoutId, int limit) {
        return payoutMapper.findDuePayoutIds(payoutDate, afterPayoutId, limit);
    }
}