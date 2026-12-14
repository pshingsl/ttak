package com.ttak.payout.batch;

import com.ttak.payout.service.PayoutProcessService;
import com.ttak.payout.service.PayoutQueryService;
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
 * 지급 배치의 실제 일 (FR-PAY-01, POL-18, POL-20). 지급일이 된 지급 대기·진행 중 지급을 하나씩 처리한다.
 * 지급 하나는 PayoutProcessService가 트랜잭션 두 개 + 사이의 은행 호출로 처리한다 (12-3).
 *
 * [대상 읽기] 지급 ID 순서로, 마지막 ID 다음부터 (conventions.md 17장: 처리하면 결과가 바뀌는 조건으로 OFFSET 금지).
 * 진행 중으로 남는 지급(응답 없음, 점검 중)도 이번 실행에서는 한 번만 처리하고 지나간다.
 *
 * [결과 세기] 지급 완료 = 쓰기, 관리자 확인 대기·오류 = 건너뜀(skip), 진행 중·건너뜀 = 걸러짐(filter)
 * [오류] 지급 하나에서 예외가 나도 다음 지급을 계속한다. 그 지급은 다음 실행(30분 뒤)에 다시 대상이 된다.
 *        계좌번호가 섞일 수 있어서 예외 메시지는 로그에 남기지 않는다 (예외 이름만)
 */
@Component
@RequiredArgsConstructor
public class PayoutTasklet implements Tasklet {

    private static final Logger log = LoggerFactory.getLogger(PayoutTasklet.class);

    static final int PAGE_SIZE = 100;

    private final PayoutQueryService queryService;
    private final PayoutProcessService processService;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        long jobExecutionId = contribution.getStepExecution().getJobExecutionId();
        LocalDate payoutDate = contribution.getStepExecution().getJobParameters()
                .getLocalDate(PayoutParametersValidator.PAYOUT_DATE);
        log.info("지급 배치 시작: jobExecutionId={}, 지급일 {} 이전 지급", jobExecutionId, payoutDate);

        long lastPayoutId = 0;
        long paid = 0;
        long waitingAdmin = 0;
        long inProgress = 0;
        long skipped = 0;
        long failed = 0;
        while (true) {
            List<Long> payoutIds = queryService.findDuePayoutIds(payoutDate, lastPayoutId, PAGE_SIZE);
            if (payoutIds.isEmpty()) {
                break;
            }
            for (long payoutId : payoutIds) {
                lastPayoutId = payoutId;
                contribution.incrementReadCount();
                try {
                    switch (processService.process(payoutId)) {
                        case PAID -> paid++;
                        case WAITING_ADMIN -> waitingAdmin++;
                        case IN_PROGRESS -> inProgress++;
                        case SKIPPED -> skipped++;
                    }
                } catch (RuntimeException e) {
                    failed++;
                    log.error("지급 처리 오류, 다음 실행에서 다시 처리: jobExecutionId={}, payoutId={}, 원인={}",
                            jobExecutionId, payoutId, e.getClass().getSimpleName());
                }
            }
        }

        contribution.incrementWriteCount(paid);
        contribution.incrementWriteSkipCount(waitingAdmin + failed);
        contribution.incrementFilterCount(inProgress + skipped);
        log.info("지급 배치 끝: jobExecutionId={}, 완료 {}건, 관리자 확인 대기 {}건, 진행 중 {}건, 건너뜀 {}건, 오류 {}건",
                jobExecutionId, paid, waitingAdmin, inProgress, skipped, failed);
        return RepeatStatus.FINISHED;
    }
}