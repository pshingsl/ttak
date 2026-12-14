package com.ttak.settlement.service;

import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.payout.service.PayoutService;
import com.ttak.seller.dto.SettlementAccountSnapshot;
import com.ttak.seller.service.SellerAccountQueryService;
import com.ttak.settlement.domain.Settlement;
import com.ttak.settlement.domain.SettlementFailure;
import com.ttak.settlement.domain.SettlementPeriod;
import com.ttak.settlement.domain.SettlementPeriodPolicy;
import com.ttak.settlement.domain.SettlementStatus;
import com.ttak.settlement.mapper.SettlementFailureMapper;
import com.ttak.settlement.mapper.SettlementMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 정산 2차 확정 (FR-STL-04, POL-17, T-41 + T-50). 판매자 한 명 = 트랜잭션 하나.
 * 한 트랜잭션에서: 정산 잠금 → 계좌 고정·CONFIRMED(도메인) → 조건부 UPDATE → 지급 READY.
 * 정산은 확정됐는데 지급이 없거나, 지급만 있고 정산은 PENDING인 상태가 생기지 않는다.
 */
@Service
@RequiredArgsConstructor
public class SettlementSecondConfirmService {

    /** 판매자 한 명의 결과 */
    public enum Result {
        CONFIRMED,       // 확정하고 지급 대기를 만들었다
        NOT_PENDING      // 잠그고 보니 이미 PENDING이 아니다 (다른 실행이 먼저 확정)
    }

    private final SettlementMapper settlementMapper;
    private final SettlementFailureMapper settlementFailureMapper;
    private final SellerAccountQueryService sellerAccountQueryService;   // 다른 기능은 서비스로 (CLAUDE.md)
    private final PayoutService payoutService;
    private final TtakPolicyProperties policy;
    private final Clock clock;

    /** 2차 확정 대상 판매자 한 쪽. 마지막 판매자 다음부터 */
    @Transactional(readOnly = true)
    public List<Long> findTargetSellerIds(LocalDateTime periodStart, long afterSellerId, int limit) {
        return settlementMapper.findPendingSellerIds(periodStart, afterSellerId, limit);
    }

    @Transactional
    public Result confirmSeller(long sellerId, SettlementPeriod period) {
        Settlement settlement = settlementMapper.findBySellerAndPeriodForUpdate(sellerId, period.start()).orElse(null);
        if (settlement == null || settlement.getStatus() != SettlementStatus.PENDING) {
            return Result.NOT_PENDING;
        }

        // 계좌는 지금 판매자 계좌를 복사해 고정한다. 이후 바꿔도 이번 지급에는 영향 없음 (POL-17 3번)
        SettlementAccountSnapshot account = sellerAccountQueryService.getSettlementAccount(sellerId);
        LocalDate payoutDate = new SettlementPeriodPolicy(policy.settlementCycle()).payoutDateOf(period);
        LocalDateTime now = LocalDateTime.now(clock);

        settlement.secondConfirm(account.bankCode(), account.accountNumberEnc(), account.accountNumberMasked(),
                account.accountHolder(), payoutDate, now);
        if (settlementMapper.secondConfirm(settlement) == 0) {
            throw new IllegalStateException("잠근 정산의 2차 확정 UPDATE가 0행: settlementId=" + settlement.getSettlementId());
        }
        // T-50: 같은 트랜잭션에서 지급 대기 (POL-17 4번). 지급 배치(#12)는 지급일이 된 READY만 처리한다
        payoutService.createReady(settlement.getSettlementId(), sellerId, settlement.getPayoutAmount().value(), payoutDate);
        return Result.CONFIRMED;
    }

    /** 실패한 판매자 기록 (1차 확정과 같음, conventions.md 17장) */
    @Transactional
    public void recordFailure(long jobExecutionId, String jobName, long sellerId, LocalDateTime periodStart,
                              Throwable error) {
        settlementFailureMapper.insert(SettlementFailure.of(jobExecutionId, jobName, sellerId, periodStart, error,
                LocalDateTime.now(clock)));
    }
}