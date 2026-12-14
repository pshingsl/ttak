package com.ttak.payout.batch;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 지급 배치 (FR-PAY-01, POL-18: 지급일 10:00, 이후 17:00까지 30분마다).
 * 단계: 지급 처리 → 그날 지급 완료분 정합성 점검. 실행 인자는 payoutDate(필수), requestedAt.
 * 트랜잭션 관리자를 주지 않는 이유는 정산 배치와 같다 (지급마다 따로 커밋, ADR 0003). 은행 호출은 트랜잭션 밖이어야 한다 (POL-30)
 */
@Configuration
public class PayoutJobConfig {

    public static final String JOB_NAME = "payoutJob";
    public static final String STEP_NAME = "payoutStep";
    public static final String CHECK_STEP_NAME = "payoutCheckStep";

    @Bean
    public Job payoutJob(JobRepository jobRepository, Step payoutStep, Step payoutCheckStep) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .validator(new PayoutParametersValidator())
                .start(payoutStep)
                .next(payoutCheckStep)
                .build();
    }

    @Bean
    public Step payoutStep(JobRepository jobRepository, PayoutTasklet tasklet) {
        return new StepBuilder(STEP_NAME, jobRepository)
                .tasklet(tasklet)
                .build();
    }

    @Bean
    public Step payoutCheckStep(JobRepository jobRepository, PayoutConsistencyCheckTasklet tasklet) {
        return new StepBuilder(CHECK_STEP_NAME, jobRepository)
                .tasklet(tasklet)
                .build();
    }
}