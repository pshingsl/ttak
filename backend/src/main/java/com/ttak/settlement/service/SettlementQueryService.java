package com.ttak.settlement.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.Money;
import com.ttak.common.response.PageResponse;
import com.ttak.payout.service.PayoutService;
import com.ttak.settlement.domain.SettlementBalance;
import com.ttak.settlement.domain.SettlementSearchRange;
import com.ttak.settlement.domain.SettlementStatus;
import com.ttak.settlement.dto.AdminSettlementDetailResponse;
import com.ttak.settlement.dto.AdminSettlementResponse;
import com.ttak.settlement.dto.SettlementDetailResponse;
import com.ttak.settlement.dto.SettlementItemRow;
import com.ttak.settlement.dto.SettlementResponse;
import com.ttak.settlement.dto.SettlementRow;
import com.ttak.settlement.dto.SettlementSummaryResponse;
import com.ttak.settlement.mapper.SettlementItemMapper;
import com.ttak.settlement.mapper.SettlementMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * 정산 조회 (FR-STL-10, api.md 4.12 ~ 4.14, 4.16). 읽기만 한다.
 * 판매자 화면은 항상 자기 sellerId로만 찾는다. 남의 정산 ID를 넣으면 "없음"(404)과 같게 답한다 (있다는 사실도 알려주지 않음).
 */
@Service
@RequiredArgsConstructor
public class SettlementQueryService {

    private final SettlementMapper settlementMapper;
    private final SettlementItemMapper settlementItemMapper;
    private final PayoutService payoutService;   // 다른 기능은 서비스로 (CLAUDE.md)

    // =================================================================
    // 판매자
    // =================================================================

    /** 정산 요약 (api.md 4.12) */
    @Transactional(readOnly = true)
    public SettlementSummaryResponse getSummary(long sellerId) {
        SettlementBalance balance = SettlementBalance.fromPayableTotal(
                Money.of(settlementItemMapper.sumPayableSettleAmount(sellerId)));
        LocalDate nextPayoutDate = payoutService.findNextPayoutDate(sellerId).orElse(null);
        SettlementSummaryResponse.LastSettlement last = settlementMapper.findLatestRow(sellerId)
                .map(SettlementSummaryResponse.LastSettlement::from)
                .orElse(null);
        return new SettlementSummaryResponse(balance.pending().value(), balance.outstanding().value(),
                nextPayoutDate, last);
    }

    /** 정산 내역 (api.md 4.13) */
    @Transactional(readOnly = true)
    public PageResponse<SettlementResponse> getMySettlements(long sellerId, SettlementStatus status,
                                                             SettlementSearchRange range, int page, int size) {
        long offset = (long) page * size;   // int끼리 곱하면 넘칠 수 있어서 long으로
        List<SettlementResponse> content = settlementMapper
                .findRows(sellerId, status, range.start(), range.end(), size, offset).stream()
                .map(SettlementResponse::from)
                .toList();
        long total = settlementMapper.countRows(sellerId, status, range.start(), range.end());
        return PageResponse.of(content, page, size, total);
    }

    /** 정산 상세 (api.md 4.14). 없거나 내 정산이 아니면 404 SETTLEMENT_NOT_FOUND */
    @Transactional(readOnly = true)
    public SettlementDetailResponse getMySettlement(long sellerId, long settlementId) {
        SettlementRow row = settlementMapper.findRow(settlementId, sellerId)
                .orElseThrow(() -> notFound(settlementId));
        return SettlementDetailResponse.of(row, itemsOf(row));
    }

    // =================================================================
    // 관리자
    // =================================================================

    /** 정산 목록 (api.md 4.16). sellerId가 null이면 모든 판매자 */
    @Transactional(readOnly = true)
    public PageResponse<AdminSettlementResponse> getSettlements(Long sellerId, SettlementStatus status,
                                                                SettlementSearchRange range, int page, int size) {
        long offset = (long) page * size;
        List<AdminSettlementResponse> content = settlementMapper
                .findRows(sellerId, status, range.start(), range.end(), size, offset).stream()
                .map(AdminSettlementResponse::from)
                .toList();
        long total = settlementMapper.countRows(sellerId, status, range.start(), range.end());
        return PageResponse.of(content, page, size, total);
    }

    /** 정산 상세 (api.md 4.16). 없으면 404 SETTLEMENT_NOT_FOUND */
    @Transactional(readOnly = true)
    public AdminSettlementDetailResponse getSettlement(long settlementId) {
        SettlementRow row = settlementMapper.findRow(settlementId, null)
                .orElseThrow(() -> notFound(settlementId));
        return AdminSettlementDetailResponse.of(row, itemsOf(row));
    }

    // =================================================================

    private List<SettlementItemRow> itemsOf(SettlementRow row) {
        return settlementItemMapper.findRowsBySettlement(row.settlementId(), row.sellerId());
    }

    private static BusinessException notFound(long settlementId) {
        return new BusinessException(ErrorCode.SETTLEMENT_NOT_FOUND, "settlementId=" + settlementId);
    }
}