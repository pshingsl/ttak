package com.ttak.settlement.service;

import com.ttak.settlement.domain.Settlement;
import com.ttak.settlement.domain.SettlementFailure;
import com.ttak.settlement.domain.SettlementItem;
import com.ttak.settlement.domain.SettlementPeriod;
import com.ttak.settlement.mapper.SettlementFailureMapper;
import com.ttak.settlement.mapper.SettlementItemMapper;
import com.ttak.settlement.mapper.SettlementMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 정산 1차 확정 (FR-STL-01 ~ 03, POL-16, T-40 + T-31). 판매자 한 명 = 트랜잭션 하나 (POL-29, conventions.md 17장).
 */
@Service
@RequiredArgsConstructor
public class SettlementFirstConfirmService {

    /** 판매자 한 명의 결과 */
    public enum Result {
        CREATED,          // 정산 예정을 만들었다
        ALREADY_EXISTS,   // 이 기간 정산이 이미 있다 (다시 실행). 남은 대기 항목은 다음 정산으로 간다 (POL-16)
        NOTHING           // 잠그고 다시 보니 넣을 항목이 없다 (다른 실행이 먼저 가져감)
    }

    private final SettlementMapper settlementMapper;
    private final SettlementItemMapper settlementItemMapper;
    private final SettlementFailureMapper settlementFailureMapper;
    private final Clock clock;

    /** 1차 확정 대상 판매자 한 쪽. 마지막 판매자 다음부터 */
    @Transactional(readOnly = true)
    public List<Long> findTargetSellerIds(LocalDateTime cutoff, long afterSellerId, int limit) {
        return settlementItemMapper.findPayableSellerIds(cutoff, afterSellerId, limit);
    }

    /**
     * 판매자 한 명의 정산 예정을 만든다: 항목 잠그기 → 합계 계산(도메인) → 정산 저장 → 항목을 SETTLED로.
     * 같은 판매자·기간을 두 실행이 동시에 처리하면, 늦은 쪽은 항목 잠금에서 기다렸다가 SETTLED가 된 것을 보고 NOTHING,
     * 또는 정산 INSERT에서 uk_settlement_seller_period에 걸린다 (DuplicateKeyException → 배치가 "이미 처리됨"으로 건너뜀)
     */
    @Transactional
    public Result confirmSeller(long sellerId, SettlementPeriod period) {
        if (settlementMapper.existsBySellerAndPeriod(sellerId, period.start())) {
            return Result.ALREADY_EXISTS;
        }
        List<SettlementItem> items = settlementItemMapper.findPayableForUpdate(sellerId, period.end());
        if (items.isEmpty()) {
            return Result.NOTHING;
        }

        LocalDateTime now = LocalDateTime.now(clock);   // 1차 확정 시각 (기록용). 대상 기준은 인자로 받은 기간 (POL-28)
        Settlement settlement = Settlement.firstConfirm(sellerId, period, items, now);
        settlementMapper.insert(settlement);

        List<Long> ids = items.stream().map(SettlementItem::getSettlementItemId).toList();
        int assigned = settlementItemMapper.assignToSettlement(ids, settlement.getSettlementId(), now);
        if (assigned != ids.size()) {
            // 잠근 행이라 사이에 바뀔 수 없다. 다르면 합계와 실제 항목이 어긋나므로 정산까지 모두 되돌린다
            throw new IllegalStateException("정산에 넣은 항목 수가 다름: sellerId=" + sellerId
                    + ", 읽음 " + ids.size() + ", 바뀜 " + assigned);
        }
        return Result.CREATED;
    }

    /**
     * 실패한 판매자 기록 (conventions.md 17장). 실패한 트랜잭션은 이미 되돌려졌으므로 새 트랜잭션에서 남긴다.
     * 이 기록이 실패해도 배치는 계속한다 (부르는 쪽이 잡음)
     */
    @Transactional
    public void recordFailure(long jobExecutionId, String jobName, long sellerId, LocalDateTime periodStart,
                              Throwable error) {
        settlementFailureMapper.insert(SettlementFailure.of(jobExecutionId, jobName, sellerId, periodStart, error,
                LocalDateTime.now(clock)));
    }
}