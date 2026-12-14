package com.ttak.payout.batch;

import com.ttak.payout.domain.PayoutConsistencyReport;
import com.ttak.payout.service.PayoutConsistencyService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 지급 배치의 마지막 단계: 그날 지급 완료된 것의 정합성 점검 (NFR-INT-03, 12-3 약점 ③, 11-4와 같은 방식).
 * 틀린 것이 하나라도 있으면 ERROR 로그 + 예외 → 단계와 Job이 FAILED (11-4 결정: 돈이 틀리면 멈춘다).
 */
@Component
@RequiredArgsConstructor
public class PayoutConsistencyCheckTasklet implements Tasklet {

    private static final Logger log = LoggerFactory.getLogger(PayoutConsistencyCheckTasklet.class);

    private final PayoutConsistencyService consistencyService;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        long jobExecutionId = contribution.getStepExecution().getJobExecutionId();
        LocalDate payoutDate = contribution.getStepExecution().getJobParameters()
                .getLocalDate(PayoutParametersValidator.PAYOUT_DATE);

        PayoutConsistencyReport report = consistencyService.check(payoutDate);
        if (!report.isClean()) {
            log.error("지급 정합성 점검 실패, Job을 FAILED로 끝냄: jobExecutionId={}, 날짜 {}, {}",
                    jobExecutionId, payoutDate, report.describe());
            throw new IllegalStateException("지급 정합성 점검 실패: 날짜 " + payoutDate + ", " + report.describe());
        }
        log.info("지급 정합성 점검 통과: jobExecutionId={}, 날짜 {}", jobExecutionId, payoutDate);
        return RepeatStatus.FINISHED;
    }
}