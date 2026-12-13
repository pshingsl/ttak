package com.ttak.settlement.batch;

import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.settlement.domain.SettlementPeriod;
import com.ttak.settlement.domain.SettlementPeriodPolicy;
import com.ttak.settlement.service.SettlementFirstConfirmService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * 정산 1차 확정의 실제 일. 대상 판매자를 한 쪽씩 읽고, 판매자마다 서비스를 불러 정산 예정을 만든다.
 *
 * [판매자 하나의 결과]
 *  - 만듦: 쓰기 1
 *  - 이미 있음 / 넣을 항목 없음 / 유니크 위반(동시에 다른 실행이 만듦): 걸러짐. 실패로 세지 않는다 (conventions.md 17장 "중복 방지")
 *  - 그 밖의 예외: 실패. settlement_failure에 남기고 다음 판매자로 (FR-STL-02). 다음 실행 때 다시 대상이 된다
 */
@Component
@RequiredArgsConstructor
public class SettlementFirstConfirmTasklet implements Tasklet {

    private static final Logger log = LoggerFactory.getLogger(SettlementFirstConfirmTasklet.class);

    /** 한 번에 읽는 판매자 수 (메모리·쿼리 크기 조절용 상수) */
    static final int PAGE_SIZE = 100;

    private final SettlementFirstConfirmService service;
    private final TtakPolicyProperties policy;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        long jobExecutionId = contribution.getStepExecution().getJobExecutionId();
        LocalDate periodStart = contribution.getStepExecution().getJobParameters()
                .getLocalDate(SettlementPeriodParametersValidator.PERIOD_START);   // 검증기가 이미 확인함
        SettlementPeriod period = new SettlementPeriodPolicy(policy.settlementCycle()).periodStarting(periodStart);
        log.info("정산 1차 확정 시작: jobExecutionId={}, 기간 {} ~ {}", jobExecutionId, period.start(), period.end());

        long lastSellerId = 0;
        long created = 0;
        long skipped = 0;
        long failed = 0;
        while (true) {
            // 마감 = 기간의 끝 (POL-16: 구매 확정 시각이 이번 마감 이전)
            List<Long> sellerIds = service.findTargetSellerIds(period.end(), lastSellerId, PAGE_SIZE);
            if (sellerIds.isEmpty()) {
                break;
            }
            for (long sellerId : sellerIds) {
                lastSellerId = sellerId;
                contribution.incrementReadCount();
                try {
                    if (service.confirmSeller(sellerId, period) == SettlementFirstConfirmService.Result.CREATED) {
                        created++;
                    } else {
                        skipped++;
                    }
                } catch (DuplicateKeyException e) {
                    skipped++;   // 다른 실행이 같은 판매자·기간을 먼저 만듦 (uk_settlement_seller_period)
                    log.warn("정산 1차 확정 건너뜀 (이미 처리됨): jobExecutionId={}, sellerId={}", jobExecutionId, sellerId);
                } catch (RuntimeException e) {
                    failed++;
                    log.warn("정산 1차 확정 실패, 다음 실행에서 다시 처리: jobExecutionId={}, sellerId={}, 원인={}",
                            jobExecutionId, sellerId, e.getClass().getSimpleName());
                    recordFailure(jobExecutionId, sellerId, period, e);
                }
            }
        }

        contribution.incrementWriteCount(created);
        contribution.incrementWriteSkipCount(failed);
        contribution.incrementFilterCount(skipped);
        log.info("정산 1차 확정 끝: jobExecutionId={}, 기간 시작 {}, 생성 {}건, 건너뜀 {}건, 실패 {}건",
                jobExecutionId, period.start(), created, skipped, failed);
        return RepeatStatus.FINISHED;
    }

    /** 실패 기록마저 실패하면(DB 장애 등) 로그만 남기고 계속한다. 실행 이력의 실패 건수는 그대로 남는다 */
    private void recordFailure(long jobExecutionId, long sellerId, SettlementPeriod period, RuntimeException error) {
        try {
            service.recordFailure(jobExecutionId, SettlementFirstConfirmJobConfig.JOB_NAME, sellerId, period.start(), error);
        } catch (RuntimeException e) {
            log.error("정산 실패 기록을 남기지 못함: jobExecutionId={}, sellerId={}, 원인={}",
                    jobExecutionId, sellerId, e.getClass().getSimpleName());
        }
    }
}