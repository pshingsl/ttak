package com.ttak.settlement.batch;

import com.ttak.common.config.TtakPolicyProperties;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 정산 1차 확정 배치 (FR-STL-01 ~ 03, FR-STL-05, POL-16, api.md 3.9: 매주 월요일 02:00).
 * 실행 인자: periodStart (필수, 기간 시작일), requestedAt (수동 실행) — SettlementPeriodParametersValidator
 *
 * 구조는 자동 구매 확정과 같다 (docs/decisions/0003): Tasklet 하나, 트랜잭션 관리자 없음,
 * 판매자마다 서비스 트랜잭션 하나. 한 판매자가 실패해도 다른 판매자의 정산은 커밋된다 (FR-STL-02).
 */
@Configuration
public class SettlementFirstConfirmJobConfig {

    public static final String JOB_NAME = "settlementFirstConfirmJob";
    public static final String STEP_NAME = "settlementFirstConfirmStep";
    public static final String CHECK_STEP_NAME = "settlementFirstConfirmCheckStep";

    @Bean
    public Job settlementFirstConfirmJob(JobRepository jobRepository, Step settlementFirstConfirmStep,
                                         Step settlementFirstConfirmCheckStep,
                                         TtakPolicyProperties policy) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .validator(new SettlementPeriodParametersValidator(policy))
                .start(settlementFirstConfirmStep)
                .next(settlementFirstConfirmCheckStep)   // 정합성 점검 (NFR-INT-02 ~ 04, 11-4). 앞 단계가 FAILED면 실행되지 않음
                .build();
    }

    /** 트랜잭션 관리자를 주지 않는 이유는 PurchaseAutoConfirmJobConfig와 같다 (판매자마다 따로 커밋, ADR 0003) */
    @Bean
    public Step settlementFirstConfirmStep(JobRepository jobRepository, SettlementFirstConfirmTasklet tasklet) {
        return new StepBuilder(STEP_NAME, jobRepository)
                .tasklet(tasklet)
                .build();
    }


    /** 그 기간의 정합성 점검. 틀리면 Job FAILED (11-4 결정) */
    @Bean
    public Step settlementFirstConfirmCheckStep(JobRepository jobRepository,
                                                SettlementConsistencyCheckTasklet tasklet) {
        return new StepBuilder(CHECK_STEP_NAME, jobRepository)
                .tasklet(tasklet)
                .build();
    }
}