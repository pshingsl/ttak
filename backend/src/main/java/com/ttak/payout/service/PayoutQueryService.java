package com.ttak.payout.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.response.PageResponse;
import com.ttak.payout.domain.PayoutSearchRange;
import com.ttak.payout.domain.PayoutStatus;
import com.ttak.payout.dto.AdminPayoutDetailResponse;
import com.ttak.payout.dto.AdminPayoutResponse;
import com.ttak.payout.dto.PayoutAttemptResponse;
import com.ttak.payout.dto.PayoutRow;
import com.ttak.payout.mapper.PayoutAttemptMapper;
import com.ttak.payout.mapper.PayoutMapper;
import com.ttak.settlement.dto.SettlementAccountView;
import com.ttak.settlement.service.SettlementPayoutService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** 지급 조회 (배치 대상, 관리자 지급 목록·상세). 읽기만 한다 */
@Service
@RequiredArgsConstructor
public class PayoutQueryService {

    private final PayoutMapper payoutMapper;
    private final PayoutAttemptMapper payoutAttemptMapper;
    private final SettlementPayoutService settlementPayoutService;   // 다른 기능은 서비스로 (CLAUDE.md)

    /**
     * 지급 배치 대상: 지급일이 payoutDate 이전(포함)이고 지급 대기·진행 중인 지급을 afterPayoutId 다음부터 limit개.
     * 지난 지급일의 것도 포함한다 (11-2 약점 ②: 2차 확정이 늦어 지급일이 이미 지난 지급)
     */
    @Transactional(readOnly = true)
    public List<Long> findDuePayoutIds(LocalDate payoutDate, long afterPayoutId, int limit) {
        return payoutMapper.findDuePayoutIds(payoutDate, afterPayoutId, limit);
    }

    // =================================================================
    // 관리자 (api.md 4.16)
    // =================================================================

    /** 지급 목록. sellerId·status가 null이면 조건 없음 */
    @Transactional(readOnly = true)
    public PageResponse<AdminPayoutResponse> getPayouts(Long sellerId, PayoutStatus status, PayoutSearchRange range,
                                                        int page, int size) {
        long offset = (long) page * size;   // int끼리 곱하면 넘칠 수 있어서 long으로
        List<AdminPayoutResponse> content = payoutMapper
                .findRows(sellerId, status, range.from(), range.to(), size, offset).stream()
                .map(AdminPayoutResponse::from)
                .toList();
        long total = payoutMapper.countRows(sellerId, status, range.from(), range.to());
        return PageResponse.of(content, page, size, total);
    }

    /**
     * 지급 상세: 보낸 계좌(가린 값) + 시도 이력. 없으면 404 PAYOUT_NOT_FOUND.
     * 지급·계좌·시도를 트랜잭션 하나에서 읽어, 배치가 도는 중에 봐도 같은 시점의 값이 나오게 한다
     */
    @Transactional(readOnly = true)
    public AdminPayoutDetailResponse getPayout(long payoutId) {
        PayoutRow row = payoutMapper.findRow(payoutId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYOUT_NOT_FOUND, "payoutId=" + payoutId));
        SettlementAccountView account = settlementPayoutService.getAccountView(row.settlementId());
        List<PayoutAttemptResponse> attempts = payoutAttemptMapper.findByPayoutId(payoutId).stream()
                .map(PayoutAttemptResponse::from)
                .toList();
        return AdminPayoutDetailResponse.of(row, account, attempts);
    }
}