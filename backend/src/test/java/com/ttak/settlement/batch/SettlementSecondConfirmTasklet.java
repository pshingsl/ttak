package com.ttak.settlement.batch;

import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.settlement.domain.SettlementPeriod;
import com.ttak.settlement.domain.SettlementPeriodPolicy;
import com.ttak.settlement.service.SettlementSecondConfirmService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * 정산 2차 확정의 실제 일. 1차 확정 완료를 확인한 뒤, 그 기간의 PENDING 정산을 판매자마다 확정한다.
 * 결과 세기와 실패 처리는 1차 확정과 같다 (확정 = 쓰기, 이미 확정 = 걸러짐, 예외 = 실패 기록 후 다음 판매자).
 */
@Component
@RequiredArgsConstructor
public class SettlementSecondConfirmTasklet implements Tasklet {

    private static final Logger log = LoggerFactory.getLogger(SettlementSecondConfirmTasklet.class);

    static final int PAGE_SIZE = 100;

    private final SettlementSecondConfirmService service;
    private final FirstConfirmCompletionChecker firstConfirmCompletion;
    private final TtakPolicyProperties policy;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        long jobExecutionId = contribution.getStepExecution().getJobExecutionId();
        LocalDate periodStart = contribution.getStepExecution().getJobParameters()
                .getLocalDate(SettlementPeriodParametersValidator.PERIOD_START);
        SettlementPeriod period = new SettlementPeriodPolicy(policy.settlementCycle()).periodStarting(periodStart);

        if (!firstConfirmCompletion.isCompleted(periodStart)) {
            // POL-17: 1차 확정이 끝나지 않았으면 실행하지 않는다. 예외로 끝내서 Job이 FAILED로 남게 한다 (실행 이력에서 보임)
            throw new IllegalStateException("1차 확정이 끝나지 않은 기간: periodStart=" + periodStart);
        }
        log.info("정산 2차 확정 시작: jobExecutionId={}, 기간 {} ~ {}", jobExecutionId, period.start(), period.end());

        long lastSellerId = 0;
        long confirmed = 0;
        long skipped = 0;
        long failed = 0;
        while (true) {
            List<Long> sellerIds = service.findTargetSellerIds(period.start(), lastSellerId, PAGE_SIZE);
            if (sellerIds.isEmpty()) {
                break;
            }
            for (long sellerId : sellerIds) {
                lastSellerId = sellerId;
                contribution.incrementReadCount();
                try {
                    if (service.confirmSeller(sellerId, period) == SettlementSecondConfirmService.Result.CONFIRMED) {
                        confirmed++;
                    } else {
                        skipped++;
                    }
                } catch (RuntimeException e) {
                    failed++;
                    log.warn("정산 2차 확정 실패, 다음 실행에서 다시 처리: jobExecutionId={}, sellerId={}, 원인={}",
                            jobExecutionId, sellerId, e.getClass().getSimpleName());
                    recordFailure(jobExecutionId, sellerId, period, e);
                }
            }
        }

        contribution.incrementWriteCount(confirmed);
        contribution.incrementWriteSkipCount(failed);
        contribution.incrementFilterCount(skipped);
        log.info("정산 2차 확정 끝: jobExecutionId={}, 기간 시작 {}, 확정 {}건, 건너뜀 {}건, 실패 {}건",
                jobExecutionId, period.start(), confirmed, skipped, failed);
        return RepeatStatus.FINISHED;
    }

    private void recordFailure(long jobExecutionId, long sellerId, SettlementPeriod period, RuntimeException error) {
        try {
            service.recordFailure(jobExecutionId, SettlementSecondConfirmJobConfig.JOB_NAME, sellerId, period.start(), error);
        } catch (RuntimeException e) {
            log.error("정산 실패 기록을 남기지 못함: jobExecutionId={}, sellerId={}, 원인={}",
                    jobExecutionId, sellerId, e.getClass().getSimpleName());
        }
    }
}