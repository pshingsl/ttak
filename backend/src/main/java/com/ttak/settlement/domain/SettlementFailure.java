package com.ttak.settlement.domain;

import com.ttak.common.exception.BusinessException;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 정산 배치에서 실패한 판매자 기록 (ERD settlement_failure, conventions.md 17장).
 * 다음 실행 때 데이터 상태로 다시 대상이 되므로, 이 기록은 "무슨 일이 있었나"를 남기는 용도다.
 */
@Getter
public class SettlementFailure {

    private Long settlementFailureId;
    private long jobExecutionId;
    private String jobName;
    private long sellerId;
    private LocalDateTime periodStart;
    private String errorMessage;
    private LocalDateTime createdAt;

    private SettlementFailure() {
    }

    public static SettlementFailure of(long jobExecutionId, String jobName, long sellerId, LocalDateTime periodStart,
                                       Throwable error, LocalDateTime now) {
        SettlementFailure failure = new SettlementFailure();
        failure.jobExecutionId = jobExecutionId;
        failure.jobName = Objects.requireNonNull(jobName, "jobName");
        failure.sellerId = sellerId;
        failure.periodStart = Objects.requireNonNull(periodStart, "periodStart");
        failure.errorMessage = describe(error);
        failure.createdAt = Objects.requireNonNull(now, "now");
        return failure;
    }

    /**
     * 예외 종류 + 우리 에러 코드만 (11-0 결정). 예: "BusinessException SELLER_NOT_FOUND", "DataIntegrityViolationException".
     * 예외 메시지는 넣지 않는다: DB 예외 메시지에는 SQL과 값이 섞일 수 있다 (CLAUDE.md)
     */
    static String describe(Throwable error) {
        if (error instanceof BusinessException business) {
            return "BusinessException " + business.getErrorCode().name();
        }
        return error == null ? "Unknown" : error.getClass().getSimpleName();
    }
}