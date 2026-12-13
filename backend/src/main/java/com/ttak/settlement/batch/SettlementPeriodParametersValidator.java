package com.ttak.settlement.batch;

import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.settlement.domain.SettlementPeriodPolicy;
import org.springframework.batch.core.job.parameters.InvalidJobParametersException;
import org.springframework.batch.core.job.parameters.JobParameter;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersValidator;

import java.time.LocalDate;
import java.util.Set;

/**
 * 정산 1차·2차 확정의 실행 인자 검사 (conventions.md 17장).
 *  - periodStart (필수, LocalDate): 정산 기간 시작일. 설정된 주기의 시작일이어야 한다 (WEEKLY면 월요일)
 *  - requestedAt (선택): 수동 실행
 *  - 그 밖의 인자는 받지 않는다
 * 틀리면 Job이 시작되지 않는다 (InvalidJobParametersException). 수요일을 넣어 기간이 겹치는 정산이 생기는 실수를 막는다.
 */
public class SettlementPeriodParametersValidator implements JobParametersValidator {

    public static final String PERIOD_START = "periodStart";
    public static final String REQUESTED_AT = "requestedAt";
    private static final Set<String> ALLOWED = Set.of(PERIOD_START, REQUESTED_AT);

    private final TtakPolicyProperties policy;

    public SettlementPeriodParametersValidator(TtakPolicyProperties policy) {
        this.policy = policy;
    }

    @Override
    public void validate(JobParameters parameters) throws InvalidJobParametersException {
        LocalDate periodStart = parameters == null ? null : parameters.getLocalDate(PERIOD_START);
        if (periodStart == null) {
            throw new InvalidJobParametersException("periodStart(LocalDate)가 필요합니다");
        }
        for (JobParameter<?> parameter : parameters.parameters()) {
            if (!ALLOWED.contains(parameter.name())) {
                throw new InvalidJobParametersException("받지 않는 실행 인자: " + parameter.name());
            }
        }
        try {
            new SettlementPeriodPolicy(policy.settlementCycle()).periodStarting(periodStart);
        } catch (IllegalArgumentException e) {
            throw new InvalidJobParametersException(e.getMessage());
        }
    }
}