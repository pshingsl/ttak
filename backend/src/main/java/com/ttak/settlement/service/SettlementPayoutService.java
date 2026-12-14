package com.ttak.settlement.service;

import com.ttak.settlement.domain.Settlement;
import com.ttak.settlement.domain.SettlementStatus;
import com.ttak.settlement.dto.SettlementPayoutAccount;
import com.ttak.settlement.dto.SettlementAccountView;
import com.ttak.settlement.mapper.SettlementMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 지급 기능이 정산을 읽고 바꾸는 창구 (CLAUDE.md: 다른 기능의 mapper를 직접 쓰지 않는다).
 */
@Service
@RequiredArgsConstructor
public class SettlementPayoutService {

    private final SettlementMapper settlementMapper;
    private final Clock clock;

    /** 지급에 쓸 고정 계좌. 2차 확정이 끝난 정산(CONFIRMED·PAID)만. 없으면 버그라 IllegalStateException */
    @Transactional(readOnly = true)
    public SettlementPayoutAccount getFixedAccount(long settlementId) {
        return settlementMapper.findPayoutAccount(settlementId)
                .orElseThrow(() -> new IllegalStateException("지급 계좌가 고정된 정산이 아닙니다: settlementId=" + settlementId));
    }

    /**
     * 관리자 지급 상세에 보여줄 고정 계좌 (#12 12-5). 가린 값만, 복호화하지 않는다 (POL-37).
     * 지급은 2차 확정 뒤에만 생기므로 없으면 버그라 IllegalStateException
     */
    @Transactional(readOnly = true)
    public SettlementAccountView getAccountView(long settlementId) {
        return settlementMapper.findAccountView(settlementId)
                .orElseThrow(() -> new IllegalStateException("지급 계좌가 고정된 정산이 아닙니다: settlementId=" + settlementId));
    }

    /**
     * T-44 정산 지급 완료. 지급 PAID(T-53)와 같은 트랜잭션에서만 (MANDATORY: 따로 부르면 예외).
     * 지급은 완료인데 정산은 CONFIRMED로 남거나, 그 반대가 생기지 않게
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void markPaid(long settlementId) {
        Settlement settlement = settlementMapper.findByIdForUpdate(settlementId)
                .orElseThrow(() -> new IllegalStateException("정산이 없습니다: settlementId=" + settlementId));
        settlement.markPaid(LocalDateTime.now(clock));
        if (settlementMapper.updateStatus(settlement, SettlementStatus.CONFIRMED) == 0) {
            throw new IllegalStateException("잠근 정산의 지급 완료 UPDATE가 0행: settlementId=" + settlementId);
        }
    }
}