package com.ttak.settlement.batch;

import lombok.RequiredArgsConstructor;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * "이 기간의 1차 확정이 성공적으로 끝났는가" (POL-17, 11-2 결정: 실행 이력으로 판단).
 * 같은 periodStart로 실행한 settlementFirstConfirmJob 중 COMPLETED가 하나라도 있으면 참이다 (수동 실행 포함).
 *
 * [데이터 상태로 판단하지 않는 이유] "마감 이전 PAYABLE 항목이 없다"로 보면, 판매자 한 명의 실패나
 * 1차 확정 뒤 늦게 처리된 자동 확정 항목 하나가 모든 판매자의 지급을 막는다.
 * 실패한 판매자는 정산이 없어서 2차 확정 대상이 아니고, 그 항목은 다음 주 1차 확정에 들어간다 (POL-16).
 *
 * [실행 이력을 읽는 비용] 1차 확정은 주 1번 + 수동 실행이라 1년에 수십 건이다. 전체를 읽어도 가볍다.
 */
@Component
@RequiredArgsConstructor
public class FirstConfirmCompletionChecker {

    private final JobRepository jobRepository;

    public boolean isCompleted(LocalDate periodStart) {
        for (JobInstance instance : jobRepository.findJobInstances(SettlementFirstConfirmJobConfig.JOB_NAME)) {
            for (JobExecution execution : jobRepository.getJobExecutions(instance)) {
                if (execution.getStatus() == BatchStatus.COMPLETED && periodStart.equals(
                        execution.getJobParameters().getLocalDate(SettlementPeriodParametersValidator.PERIOD_START))) {
                    return true;
                }
            }
        }
        return false;
    }
}