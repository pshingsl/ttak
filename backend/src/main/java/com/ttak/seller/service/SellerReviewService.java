package com.ttak.seller.service;

import com.ttak.admin.domain.AdminActionType;
import com.ttak.admin.domain.AdminAuditLog;
import com.ttak.admin.domain.AuditTargetType;
import com.ttak.admin.mapper.AdminAuditLogMapper;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.response.PageResponse;
import com.ttak.seller.domain.SellerStatus;
import com.ttak.seller.dto.AdminSellerApplicationItem;
import com.ttak.seller.dto.SellerReviewResponse;
import com.ttak.seller.mapper.SellerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 관리자의 판매자 승인·반려 (FR-SEL-03, api.md 4.4, T-71, T-72).
 *
 * [상태 변경과 작업 기록을 한 트랜잭션에서] (POL-36, E-05)
 * 기록이 실패하면 승인도 되돌린다. "승인은 됐는데 누가 했는지 모르는" 상태를 만들지 않는다.
 * 그래서 기록 INSERT를 try-catch로 감싸지 않는다. 감싸서 삼키면 기록 없이 승인이 커밋된다.
 *
 * [순서: UPDATE 먼저, 기록 나중]
 * UPDATE가 0행이면(이미 처리됨) 기록을 남기지 않고 바로 예외. 동시에 누른 두 관리자 중 진 쪽의 기록이 남지 않는다.
 */
@Service
@RequiredArgsConstructor
public class SellerReviewService {

    private final SellerMapper sellerMapper;
    private final AdminAuditLogMapper adminAuditLogMapper;
    private final Clock clock;

    /** 승인 (T-71). @param adminId 토큰에서 꺼낸 관리자 ID */
    @Transactional
    public SellerReviewResponse approve(long adminId, long sellerId) {
        LocalDateTime now = LocalDateTime.now(clock);

        if (sellerMapper.approve(sellerId, adminId, now) == 0) {
            throw notPendingOrNotFound(sellerId);
        }

        adminAuditLogMapper.insert(AdminAuditLog.statusChanged(adminId, AdminActionType.SELLER_APPROVE,
                AuditTargetType.SELLER, sellerId,
                SellerStatus.PENDING.name(), SellerStatus.APPROVED.name(), null, now));

        return new SellerReviewResponse(sellerId, SellerStatus.APPROVED.name());
    }

    /** 반려 (T-72). 사유는 요청 DTO가 비어 있지 않음을 확인했고, DB의 ck_seller_reject_reason도 막는다 */
    @Transactional
    public SellerReviewResponse reject(long adminId, long sellerId, String reason) {
        LocalDateTime now = LocalDateTime.now(clock);

        if (sellerMapper.reject(sellerId, adminId, reason, now) == 0) {
            throw notPendingOrNotFound(sellerId);
        }

        adminAuditLogMapper.insert(AdminAuditLog.statusChanged(adminId, AdminActionType.SELLER_REJECT,
                AuditTargetType.SELLER, sellerId,
                SellerStatus.PENDING.name(), SellerStatus.REJECTED.name(), reason, now));

        return new SellerReviewResponse(sellerId, SellerStatus.REJECTED.name());
    }

    /** 신청 목록 (api.md 4.4-1). page, size 범위는 컨트롤러가 검사한다 */
    @Transactional(readOnly = true)
    public PageResponse<AdminSellerApplicationItem> getApplications(SellerStatus status, int page, int size) {
        // (long) 먼저 바꾸는 이유: int끼리 곱하면 page가 아주 클 때 넘쳐서 음수가 된다
        long offset = (long) page * size;
        List<AdminSellerApplicationItem> items = sellerMapper.findApplicationsByStatus(status, size, offset);
        return PageResponse.of(items, page, size, sellerMapper.countByStatus(status));
    }

    /**
     * 0행 변경의 이유를 구분한다. 없으면 404, 있으면 이미 처리된 것이라 409.
     * 이 조회는 UPDATE 뒤라서 그 사이에 상태가 또 바뀔 수 있지만, "없다/있다"는 판매자 행을 지우지 않으므로 바뀌지 않는다.
     */
    private BusinessException notPendingOrNotFound(long sellerId) {
        if (!sellerMapper.existsById(sellerId)) {
            return new BusinessException(ErrorCode.SELLER_NOT_FOUND, "sellerId=" + sellerId);
        }
        return new BusinessException(ErrorCode.SELLER_NOT_PENDING, "sellerId=" + sellerId);
    }
}