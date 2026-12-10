package com.ttak.order.batch;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.DefaultJobParametersValidator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 자동 구매 확정 배치 (FR-CNF-02, T-22, api.md 3.9). 프로젝트의 첫 Spring Batch Job.
 *
 * [이름] conventions.md 17장. 서버에서 한 번 실행한 뒤에는 바꾸지 않는다 (BATCH_JOB_INSTANCE.JOB_NAME에 남음, A-02)
 *
 * [실행 인자]
 *  - targetDate (필수, LocalDate): 기준 날짜. 그날 00:00 이하의 자동 확정 시각을 가진 상품을 확정한다.
 *    Job 안에서 "지금"을 구하지 않는다 (POL-28). 스케줄러가 오늘 날짜를 넣는다.
 *  - requestedAt (선택, LocalDateTime): 수동 실행 때만. 같은 날짜를 새 실행으로 만들기 위함 (conventions.md 17장)
 *
 * [중복 실행] 같은 targetDate로 다시 시작하면 Spring Batch가 JobInstanceAlreadyCompleteException으로 막는다.
 * 수동 실행(requestedAt)으로 뚫려도, 대상은 "아직 ORDERED인 상품"이라 이미 확정한 상품은 다시 처리되지 않는다 (POL-29).
 */
@Configuration
public class PurchaseAutoConfirmJobConfig {

    public static final String JOB_NAME = "purchaseAutoConfirmJob";
    public static final String STEP_NAME = "purchaseAutoConfirmStep";
    public static final String TARGET_DATE = "targetDate";
    public static final String REQUESTED_AT = "requestedAt";

    @Bean
    public Job purchaseAutoConfirmJob(JobRepository jobRepository, Step purchaseAutoConfirmStep) {
        return new JobBuilder(JOB_NAME, jobRepository)
                // targetDate가 없으면 시작하지 않는다 (InvalidJobParametersException). 그 밖의 인자는 requestedAt만 허용
                .validator(new DefaultJobParametersValidator(new String[]{TARGET_DATE}, new String[]{REQUESTED_AT}))
                .start(purchaseAutoConfirmStep)
                .build();
    }

    /**
     * Step 하나, Tasklet 하나.
     * [트랜잭션 관리자를 주지 않는 이유] Tasklet Step은 트랜잭션 관리자가 없으면 "아무것도 하지 않는" 관리자
     * (ResourcelessTransactionManager)를 쓴다. 그래서 Tasklet 전체가 DB 트랜잭션 하나로 묶이지 않고,
     * 서비스의 @Transactional이 상품마다 따로 커밋한다 → 한 건이 실패해도 앞에서 처리한 건은 남는다 (POL-29 실패 격리).
     * DataSource 트랜잭션 관리자를 주면 전체가 한 트랜잭션이 되어, 마지막 한 건의 실패가 모든 확정을 되돌린다.
     * (이 선택의 이유는 docs/decisions/0003에 남긴다, conventions.md 17장)
     */
    @Bean
    public Step purchaseAutoConfirmStep(JobRepository jobRepository, PurchaseAutoConfirmTasklet tasklet) {
        return new StepBuilder(STEP_NAME, jobRepository)
                .tasklet(tasklet)
                .build();
    }
}