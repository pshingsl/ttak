package com.ttak.admin.domain;

import com.ttak.common.money.FeeRate;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 카테고리별 수수료율 한 행 (ERD fee_rate).
 * <p>
 * [이름이 FeeRate가 아닌 이유]
 * common.money.FeeRate는 "12%"라는 값 자체(값 객체)다. 이 클래스는 "의류에 2027-01-01부터 12%"라는 이력 한 줄이다.
 * 이름이 같으면 import할 때마다 헷갈려서 나눴다.
 * <p>
 * 등록 규칙(범위, 미래 시작, 5%p 확인)은 FeeRateRegistrationPolicy에 있다.
 * 이 클래스는 "규칙을 통과한 값으로 행을 만든다"만 한다.
 */
@Getter
public class CategoryFeeRate {
    private Long feeRateId;
    private Long categoryId;
    private FeeRate rate;
    private LocalDateTime validFrom;
    private FeeRateStatus status;
    private Long createdBy;
    private LocalDateTime createdAt;
    private Long canceledBy;
    private LocalDateTime canceledAt;

    private CategoryFeeRate() {
    }

    /**
     * 관리자가 등록하는 요율 (FR-ADM-01, 9-7).
     * 규칙 검사는 부르기 전에 FeeRateRegistrationPolicy.check()로 한다.
     */
    public static CategoryFeeRate register(long categoryId, FeeRate rate, LocalDateTime validFrom,
                                           long adminId, LocalDateTime now) {
        CategoryFeeRate feeRate = new CategoryFeeRate();
        feeRate.categoryId = categoryId;
        feeRate.rate = Objects.requireNonNull(rate, "rate");
        feeRate.validFrom = Objects.requireNonNull(validFrom, "validFrom");
        feeRate.status = FeeRateStatus.ACTIVE;
        feeRate.createdBy = adminId;          // 앱이 만드는 요율은 항상 관리자가 있다 (ck_fee_rate_created_by)
        feeRate.createdAt = Objects.requireNonNull(now, "now");
        return feeRate;
    }
}
