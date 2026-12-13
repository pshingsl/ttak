package com.ttak.payout.service;

import com.ttak.common.money.Money;
import com.ttak.payout.domain.Payout;
import com.ttak.payout.mapper.PayoutMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 지급 (payout 기능). #11에서는 2차 확정이 부르는 "지급 대기 만들기"만 */
@Service
@RequiredArgsConstructor
public class PayoutService {

    private final PayoutMapper payoutMapper;
    private final Clock clock;

    /**
     * T-50 지급 대기를 만든다. 2차 확정(T-41)과 같은 트랜잭션에서만 (MANDATORY: 트랜잭션 없이 부르면 예외, 10-4와 같은 이유).
     * 정산은 확정됐는데 지급이 없으면 판매자가 돈을 못 받고, 지급만 있으면 확정 안 된 금액이 나간다.
     * 금액은 long으로 받는다 (기능 사이 경계, CLAUDE.md "DTO 금액은 long")
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public long createReady(long settlementId, long sellerId, long amount, LocalDate payoutDate) {
        Payout payout = Payout.ready(settlementId, sellerId, Money.of(amount), payoutDate, LocalDateTime.now(clock));
        payoutMapper.insert(payout);
        return payout.getPayoutId();
    }
}