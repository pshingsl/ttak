package com.ttak.admin.dto;

import com.ttak.admin.domain.CategoryFeeRate;

import java.time.LocalDateTime;

/**
 * 수수료율 한 줄 (등록 결과, 이력).
 * @param createdBy 등록한 관리자. null = 마이그레이션이 넣은 초기 요율
 */
public record FeeRateResponse(long feeRateId, long categoryId, int rateBps, LocalDateTime validFrom, String status,
                              Long createdBy, LocalDateTime createdAt, LocalDateTime canceledAt) {

    public static FeeRateResponse from(CategoryFeeRate feeRate) {
        return new FeeRateResponse(feeRate.getFeeRateId(), feeRate.getCategoryId(), feeRate.getRate().basisPoints(),
                feeRate.getValidFrom(), feeRate.getStatus().name(), feeRate.getCreatedBy(), feeRate.getCreatedAt(),
                feeRate.getCanceledAt());
    }
}