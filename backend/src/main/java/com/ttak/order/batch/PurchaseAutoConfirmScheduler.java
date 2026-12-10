package com.ttak.order.batch;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.InvalidJobParametersException;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.launch.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.launch.JobRestartException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/**
 * 자동 구매 확정을 매일 정해진 시각에 시작한다 (api.md 3.9: 매일 00:10).
 * 스케줄러는 "오늘 날짜"로 인자를 만들어 시작하는 일만 한다. 업무 로직은 넣지 않는다 (conventions.md 17장).
 *
 * [ttak.batch.scheduler-enabled] 테스트에서는 false다. 켜 두면 CI가 우연히 00:10에 돌 때 배치가 끼어들어 테스트 데이터를 바꾼다.
 * [시각] cron은 설정값(ttak.batch.purchase-auto-confirm-cron), 시간대는 서울 (POL-13)
 */
@Component
@ConditionalOnProperty(prefix = "ttak.batch", name = "scheduler-enabled", havingValue = "true")
@RequiredArgsConstructor
public class PurchaseAutoConfirmScheduler {

    private static final Logger log = LoggerFactory.getLogger(PurchaseAutoConfirmScheduler.class);

    private final JobOperator jobOperator;
    private final Job purchaseAutoConfirmJob;
    private final Clock clock;

    @Scheduled(cron = "${ttak.batch.purchase-auto-confirm-cron}", zone = "Asia/Seoul")
    public void run() {
        LocalDate targetDate = LocalDate.now(clock);
        JobParameters parameters = new JobParametersBuilder()
                .addLocalDate(PurchaseAutoConfirmJobConfig.TARGET_DATE, targetDate)
                .toJobParameters();
        try {
            JobExecution execution = jobOperator.start(purchaseAutoConfirmJob, parameters);
            log.info("자동 구매 확정 실행: targetDate={}, jobExecutionId={}, status={}",
                    targetDate, execution.getId(), execution.getStatus());
        } catch (JobInstanceAlreadyCompleteException | JobExecutionAlreadyRunningException e) {
            // 같은 날짜가 이미 끝났거나 실행 중 (서버 두 대, 재시작 직후 등). 중복으로 보지 않고 건너뛴다 (POL-29)
            log.warn("자동 구매 확정 건너뜀 (이미 실행됨): targetDate={}, 이유={}", targetDate, e.getClass().getSimpleName());
        } catch (JobRestartException | InvalidJobParametersException e) {
            log.error("자동 구매 확정을 시작하지 못함: targetDate={}, 이유={}", targetDate, e.getClass().getSimpleName());
        }
    }
}