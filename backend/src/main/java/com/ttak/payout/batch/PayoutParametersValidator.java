package com.ttak.payout.batch;

import org.springframework.batch.core.job.parameters.InvalidJobParametersException;
import org.springframework.batch.core.job.parameters.JobParameter;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersValidator;

import java.time.LocalDate;
import java.util.Set;

/**
 * 지급 배치의 실행 인자 검사 (conventions.md 17장).
 *  - payoutDate (필수, LocalDate): 이 날짜까지 지급일이 된 지급을 처리한다 (payout_date ≤ payoutDate)
 *  - requestedAt (필수 아님): 실행마다 다른 값. 같은 날 30분마다 다시 실행하려면 실행 인자가 달라야 한다 (스케줄러가 넣음)
 *  - 그 밖의 인자는 받지 않는다
 */
public class PayoutParametersValidator implements JobParametersValidator {

    public static final String PAYOUT_DATE = "payoutDate";
    public static final String REQUESTED_AT = "requestedAt";
    private static final Set<String> ALLOWED = Set.of(PAYOUT_DATE, REQUESTED_AT);

    @Override
    public void validate(JobParameters parameters) throws InvalidJobParametersException {
        LocalDate payoutDate = parameters == null ? null : parameters.getLocalDate(PAYOUT_DATE);
        if (payoutDate == null) {
            throw new InvalidJobParametersException("payoutDate(LocalDate)가 필요합니다");
        }
        for (JobParameter<?> parameter : parameters.parameters()) {
            if (!ALLOWED.contains(parameter.name())) {
                throw new InvalidJobParametersException("받지 않는 실행 인자: " + parameter.name());
            }
        }
    }
}