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
 * 정산 2차 확정 배치 (FR-STL-04, POL-17, api.md 3.9: 매주 화요일 02:00).
 * 실행 인자는 1차 확정과 같다 (periodStart 필수, requestedAt 선택).
 * 그 기간의 1차 확정이 끝나지 않았으면 판매자를 하나도 처리하지 않고 Job이 FAILED로 끝난다
 * (나중에 1차를 끝내고 같은 인자로 다시 시작하면 이어서 실행된다: FAILED 실행은 다시 시작할 수 있음).
 */
@Configuration
public class SettlementSecondConfirmJobConfig {

    public static final String JOB_NAME = "settlementSecondConfirmJob";
    public static final String STEP_NAME = "settlementSecondConfirmStep";
    public static final String CHECK_STEP_NAME = "settlementSecondConfirmCheckStep";

    @Bean
    public Job settlementSecondConfirmJob(JobRepository jobRepository, Step settlementSecondConfirmStep,
                                          Step settlementSecondConfirmCheckStep,
                                          TtakPolicyProperties policy) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .validator(new SettlementPeriodParametersValidator(policy))
                .start(settlementSecondConfirmStep)
                .next(settlementSecondConfirmCheckStep)   // 정합성 점검 (NFR-INT-02 ~ 04, 11-4). 앞 단계가 FAILED면 실행되지 않음
                .build();
    }

    /** 트랜잭션 관리자를 주지 않는 이유는 1차 확정과 같다 (판매자마다 따로 커밋, ADR 0003) */
    @Bean
    public Step settlementSecondConfirmStep(JobRepository jobRepository, SettlementSecondConfirmTasklet tasklet) {
        return new StepBuilder(STEP_NAME, jobRepository)
                .tasklet(tasklet)
                .build();
    }


    /** 그 기간의 정합성 점검. 틀리면 Job FAILED (11-4 결정) */
    @Bean
    public Step settlementSecondConfirmCheckStep(JobRepository jobRepository,
                                                 SettlementConsistencyCheckTasklet tasklet) {
        return new StepBuilder(CHECK_STEP_NAME, jobRepository)
                .tasklet(tasklet)
                .build();
    }
}