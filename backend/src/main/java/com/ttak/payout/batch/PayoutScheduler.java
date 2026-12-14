package com.ttak.payout.batch;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.InvalidJobParametersException;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.launch.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.launch.JobRestartException;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * 지급 배치를 정해진 시각에 시작한다 (POL-18: 10:00, 이후 17:00까지 30분마다. 매일 실행하고 지급일이 된 것만 처리).
 * 인자: payoutDate = 오늘, requestedAt = 지금 (같은 날 여러 번 실행하려면 인자가 달라야 함).
 *
 * [앞 실행이 아직 돌고 있으면 건너뜀] (#12 결정) 둘이 겹치면 한쪽이 "보내는 중"인 시도를 보고 조회했다가
 * 기록이 아직 없어 실패로 오판할 수 있다. 실행 중 판단은 Spring Batch 실행 이력(JobRepository)으로 한다.
 * 이 시각을 정하는 곳은 배치 밖(스케줄러)이라 Clock을 써도 된다 (Job 안에서는 인자만 씀)
 */
@Component
@ConditionalOnProperty(prefix = "ttak.batch", name = "scheduler-enabled", havingValue = "true")
@RequiredArgsConstructor
public class PayoutScheduler {

    private static final Logger log = LoggerFactory.getLogger(PayoutScheduler.class);

    private final JobOperator jobOperator;
    private final JobRepository jobRepository;
    private final Job payoutJob;
    private final Clock clock;

    @Scheduled(cron = "${ttak.batch.payout-cron}", zone = "Asia/Seoul")
    @Scheduled(cron = "${ttak.batch.payout-last-cron}", zone = "Asia/Seoul")
    public void run() {
        Set<JobExecution> running = jobRepository.findRunningJobExecutions(PayoutJobConfig.JOB_NAME);
        if (!running.isEmpty()) {
            log.warn("지급 배치 건너뜀: 앞 실행이 아직 진행 중 (jobExecutionId={})",
                    running.stream().map(JobExecution::getId).toList());
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        try {
            JobExecution execution = jobOperator.start(payoutJob, new JobParametersBuilder()
                    .addLocalDate(PayoutParametersValidator.PAYOUT_DATE, now.toLocalDate())
                    .addLocalDateTime(PayoutParametersValidator.REQUESTED_AT, now)
                    .toJobParameters());
            log.info("지급 배치 실행: payoutDate={}, jobExecutionId={}, status={}",
                    now.toLocalDate(), execution.getId(), execution.getStatus());
        } catch (JobInstanceAlreadyCompleteException | JobExecutionAlreadyRunningException e) {
            log.warn("지급 배치 건너뜀 (이미 실행됨): 이유={}", e.getClass().getSimpleName());
        } catch (JobRestartException | InvalidJobParametersException e) {
            log.error("지급 배치를 시작하지 못함: 이유={}", e.getClass().getSimpleName());
        }
    }
}