package com.ttak.admin.service;

import com.ttak.admin.domain.AdminAuditLog;
import com.ttak.admin.domain.CategoryFeeRate;
import com.ttak.admin.domain.FeeRateRegistrationPolicy;
import com.ttak.admin.dto.FeeRateRegisterRequest;
import com.ttak.admin.dto.FeeRateResponse;
import com.ttak.admin.mapper.AdminAuditLogMapper;
import com.ttak.admin.mapper.FeeRateMapper;
import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.FeeRate;
import com.ttak.product.service.ProductQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 관리자 수수료율 등록·이력 (FR-ADM-01, POL-03, POL-36, api.md 4.15).
 * 규칙은 FeeRateRegistrationPolicy(도메인), 이 서비스는 순서와 저장만 한다.
 */
@Service
@RequiredArgsConstructor
public class FeeRateAdminService {

    private final FeeRateMapper feeRateMapper;
    private final FeeRateQueryService feeRateQueryService;
    private final AdminAuditLogMapper adminAuditLogMapper;
    private final ProductQueryService productQueryService;   // 카테고리는 product 기능 (conventions.md 1장)
    private final TtakPolicyProperties policy;
    private final Clock clock;

    /**
     * 등록. 새 행을 추가하기만 하고 기존 행은 건드리지 않는다 (이전 요율의 끝 = 새 요율의 시작, POL-03).
     * 요율 저장과 작업 기록은 한 트랜잭션: 기록이 실패하면 등록도 되돌린다 (POL-36)
     */
    @Transactional
    public FeeRateResponse register(long adminId, FeeRateRegisterRequest request) {
        long categoryId = request.categoryId();
        if (!productQueryService.categoryExists(categoryId)) {
            throw new BusinessException(ErrorCode.CATEGORY_NOT_FOUND, "categoryId=" + categoryId);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime validFrom = request.validFrom();
        Optional<FeeRate> previous = feeRateQueryService.rateJustBefore(categoryId, validFrom);

        // 범위 → 미래 시작 → 직전 요율과 5%p (규칙은 도메인에)
        FeeRate rate = registrationPolicy().check(request.rateBps(), validFrom, previous,
                request.confirmLargeChange(), now);

        CategoryFeeRate feeRate = CategoryFeeRate.register(categoryId, rate, validFrom, adminId, now);
        feeRateMapper.insert(feeRate);   // 같은 시작 시각 → uk_fee_rate_active → 409 FEE_RATE_START_DUPLICATED (핸들러)

        adminAuditLogMapper.insert(AdminAuditLog.feeRateRegistered(adminId, feeRate.getFeeRateId(), categoryId,
                previous.map(FeeRate::basisPoints).orElse(null), rate.basisPoints(), validFrom, now));
        return FeeRateResponse.from(feeRate);
    }

    /** 이력 (취소 포함). categoryId가 null이면 전체 */
    @Transactional(readOnly = true)
    public List<FeeRateResponse> getHistory(Long categoryId) {
        return feeRateMapper.findHistory(categoryId).stream().map(FeeRateResponse::from).toList();
    }

    /** 정책 숫자는 설정값에서 (conventions.md 16장). 상태가 없는 작은 객체라 부를 때마다 만든다 */
    private FeeRateRegistrationPolicy registrationPolicy() {
        return new FeeRateRegistrationPolicy(policy.feeRateMaxBps(), policy.feeRateConfirmThresholdBps());
    }
}