package com.ttak.settlement.batch;

import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.settlement.domain.SettlementPeriodPolicy;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 정산 2차 확정을 정해진 시각에 시작한다 (api.md 3.9: 매주 화요일 02:00). 인자는 "바로 앞 기간의 시작일".
 * 예 (WEEKLY): 2026-12-15(화) 02:00 실행 → periodStart = 2026-12-07
 * 정산 주기를 DAILY로 바꾸면 cron도 매일로 바꿔야 한다 (application.yml 주석, POL-15)
 */
@Component
@ConditionalOnProperty(prefix = "ttak.batch", name = "scheduler-enabled", havingValue = "true")
@RequiredArgsConstructor
public class SettlementSecondConfirmScheduler {

    private static final Logger log = LoggerFactory.getLogger(SettlementSecondConfirmScheduler.class);

    private final JobOperator jobOperator;
    private final Job settlementSecondConfirmJob;
    private final TtakPolicyProperties policy;
    private final Clock clock;

    @Scheduled(cron = "${ttak.batch.settlement-second-confirm-cron}", zone = "Asia/Seoul")
    public void run() {
        LocalDate periodStart = new SettlementPeriodPolicy(policy.settlementCycle())
                .previousPeriodStart(LocalDateTime.now(clock));
        try {
            JobExecution execution = jobOperator.start(settlementSecondConfirmJob, new JobParametersBuilder()
                    .addLocalDate(SettlementPeriodParametersValidator.PERIOD_START, periodStart)
                    .toJobParameters());
            log.info("정산 2차 확정 실행: periodStart={}, jobExecutionId={}, status={}",
                    periodStart, execution.getId(), execution.getStatus());
        } catch (JobInstanceAlreadyCompleteException | JobExecutionAlreadyRunningException e) {
            log.warn("정산 2차 확정 건너뜀 (이미 실행됨): periodStart={}, 이유={}", periodStart, e.getClass().getSimpleName());
        } catch (JobRestartException | InvalidJobParametersException e) {
            log.error("정산 2차 확정을 시작하지 못함: periodStart={}, 이유={}", periodStart, e.getClass().getSimpleName());
        }
    }
}