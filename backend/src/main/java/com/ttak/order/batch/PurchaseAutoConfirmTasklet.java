package com.ttak.order.batch;

import com.ttak.order.service.OrderItemConfirmService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 자동 구매 확정의 실제 일 (T-22). 대상 ID를 한 쪽씩 읽고, 상품마다 서비스를 불러 확정한다.
 * 업무 규칙은 여기 두지 않는다: 대상 조건은 SQL, 확정 규칙은 OrderItem, 트랜잭션은 서비스가 맡는다.
 *
 * [실패 격리] 상품 하나의 실패(예외)는 잡아서 세고 다음 상품으로 넘어간다. 실패한 상품은 ORDERED로 남아 다음 실행 때 다시 대상이 된다.
 * 로그에는 상품 ID와 예외 종류만 남긴다 (DB 예외 원본 메시지에는 값이 들어 있을 수 있어서 남기지 않는다, CLAUDE.md)
 */
@Component
@RequiredArgsConstructor
public class PurchaseAutoConfirmTasklet implements Tasklet {

    private static final Logger log = LoggerFactory.getLogger(PurchaseAutoConfirmTasklet.class);

    /** 한 번에 읽는 대상 ID 수. 정책 숫자가 아니라 메모리·쿼리 크기 조절용이라 상수로 둔다 */
    static final int PAGE_SIZE = 100;

    private final OrderItemConfirmService orderItemConfirmService;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        long jobExecutionId = contribution.getStepExecution().getJobExecutionId();
        LocalDate targetDate = Objects.requireNonNull(
                contribution.getStepExecution().getJobParameters().getLocalDate(PurchaseAutoConfirmJobConfig.TARGET_DATE),
                "targetDate");   // 검증기(validator)가 먼저 막지만, 없으면 바로 멈춘다
        LocalDateTime cutoff = targetDate.atStartOfDay();   // 기준 시각: 그날 00:00 (자동 확정 시각은 항상 00:00, POL-09)
        log.info("자동 구매 확정 시작: jobExecutionId={}, targetDate={}", jobExecutionId, targetDate);

        long lastId = 0;
        long confirmed = 0;
        long skipped = 0;
        long failed = 0;
        while (true) {
            List<Long> ids = orderItemConfirmService.findAutoConfirmDueIds(cutoff, lastId, PAGE_SIZE);
            if (ids.isEmpty()) {
                break;
            }
            for (long orderItemId : ids) {
                lastId = orderItemId;
                contribution.incrementReadCount();
                try {
                    if (orderItemConfirmService.confirmAutomatically(orderItemId, cutoff)) {
                        confirmed++;
                    } else {
                        skipped++;   // 그 사이 구매자가 확정함 (실패 아님)
                    }
                } catch (RuntimeException e) {
                    failed++;
                    log.warn("자동 구매 확정 실패, 다음 실행에서 다시 처리: jobExecutionId={}, orderItemId={}, 원인={}",
                            jobExecutionId, orderItemId, e.getClass().getSimpleName());
                }
            }
        }

        // 실행 이력(BATCH_STEP_EXECUTION)에 건수를 남긴다: 확정 = 쓰기, 실패 = 쓰기 건너뜀, 이미 확정 = 걸러짐
        contribution.incrementWriteCount(confirmed);
        contribution.incrementWriteSkipCount(failed);
        contribution.incrementFilterCount(skipped);
        log.info("자동 구매 확정 끝: jobExecutionId={}, targetDate={}, 확정 {}건, 건너뜀 {}건, 실패 {}건",
                jobExecutionId, targetDate, confirmed, skipped, failed);
        return RepeatStatus.FINISHED;
    }
}