package com.ttak.settlement.batch;

import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.settlement.domain.SettlementConsistencyReport;
import com.ttak.settlement.domain.SettlementPeriod;
import com.ttak.settlement.domain.SettlementPeriodPolicy;
import com.ttak.settlement.service.SettlementConsistencyService;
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
 * 정산 1차·2차 확정 Job의 마지막 단계: 그 기간의 정합성 점검 (requirements.md NFR-INT-02 ~ 04, 11-4 결정).
 * 틀린 것이 하나라도 있으면 ERROR 로그를 남기고 예외로 끝낸다 → 단계와 Job이 FAILED.
 *  - 1차 확정이 FAILED면 2차 확정은 실행 이력 게이트(FirstConfirmCompletionChecker)에 막혀 지급까지 가지 않는다
 *  - 데이터를 고친 뒤 같은 인자로 다시 시작하면, 끝난 앞 단계는 건너뛰고 이 점검만 다시 한다 (Spring Batch 재시작 규칙)
 * 두 Job이 같은 Tasklet을 쓴다 (실행 인자 periodStart가 같다)
 */
@Component
@RequiredArgsConstructor
public class SettlementConsistencyCheckTasklet implements Tasklet {

    private static final Logger log = LoggerFactory.getLogger(SettlementConsistencyCheckTasklet.class);

    private final SettlementConsistencyService consistencyService;
    private final TtakPolicyProperties policy;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        long jobExecutionId = contribution.getStepExecution().getJobExecutionId();
        LocalDate periodStart = contribution.getStepExecution().getJobParameters()
                .getLocalDate(SettlementPeriodParametersValidator.PERIOD_START);
        SettlementPeriod period = new SettlementPeriodPolicy(policy.settlementCycle()).periodStarting(periodStart);

        SettlementConsistencyReport report = consistencyService.check(period);
        if (!report.isClean()) {
            log.error("정합성 점검 실패, Job을 FAILED로 끝냄: jobExecutionId={}, 기간 시작 {}, {}",
                    jobExecutionId, period.start(), report.describe());
            throw new IllegalStateException("정합성 점검 실패: 기간 시작 " + period.start() + ", " + report.describe());
        }
        log.info("정합성 점검 통과: jobExecutionId={}, 기간 시작 {}", jobExecutionId, period.start());
        return RepeatStatus.FINISHED;
    }
}