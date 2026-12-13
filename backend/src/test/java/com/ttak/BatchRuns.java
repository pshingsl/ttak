package com.ttak;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 배치 테스트 도우미 (#10 10-6 약점 2, #11 11-0).
 *
 * [왜 필요한가] 배치 테스트는 @Transactional을 쓸 수 없어서 실행 이력(BATCH_*)이 테스트끼리 남는다.
 * 같은 Job을 같은 인자로 다시 시작하면 Spring Batch가 "이미 끝난 실행"으로 보고 막는다 (JobInstanceAlreadyCompleteException).
 * 그래서 테스트마다 날짜를 겹치지 않게 골라야 했다. 이 도우미는 수동 실행처럼 requestedAt을 매번 다르게 넣어서,
 * 날짜가 겹쳐도 항상 새 실행이 되게 한다 (conventions.md 17장: requestedAt은 같은 기간을 새 실행으로 만드는 인자).
 *
 * "같은 인자로 두 번 실행하면 막힌다"를 확인하는 테스트는 이 도우미를 쓰지 않고 직접 같은 인자를 넣는다.
 */
public final class BatchRuns {

    /** 수동 실행 인자 이름. 모든 Job이 같은 이름을 쓴다 (conventions.md 17장 "실행 인자") */
    public static final String REQUESTED_AT = "requestedAt";

    /** 실행마다 1초씩 다른 requestedAt. 한 JVM 안의 모든 테스트가 같이 써서 겹치지 않는다 */
    private static final AtomicLong SEQUENCE = new AtomicLong();
    private static final LocalDateTime BASE = LocalDateTime.of(2000, 1, 1, 0, 0);

    private BatchRuns() {
    }

    /**
     * 날짜 인자 하나(targetDate 또는 periodStart)로 Job을 새 실행으로 시작한다. 끝날 때까지 기다린 결과를 돌려준다
     * (JobOperator 기본 설정은 같은 스레드에서 실행).
     */
    public static JobExecution start(JobOperator jobOperator, Job job, String dateKey, LocalDate date) throws Exception {
        return jobOperator.start(job, new JobParametersBuilder()
                .addLocalDate(dateKey, date)
                .addLocalDateTime(REQUESTED_AT, BASE.plusSeconds(SEQUENCE.incrementAndGet()))
                .toJobParameters());
    }
}