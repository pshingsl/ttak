package com.ttak.payout.batch;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 지급 배치 스케줄러 (POL-18, #12 결정: 앞 실행이 돌고 있으면 건너뜀). Spring 없이 가짜 객체로 확인한다
 */
class PayoutSchedulerTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-16T01:30:00Z"), ZoneId.of("Asia/Seoul"));   // 10:30 KST

    private final JobOperator jobOperator = mock(JobOperator.class);
    private final JobRepository jobRepository = mock(JobRepository.class);
    private final Job payoutJob = mock(Job.class);
    private final PayoutScheduler scheduler = new PayoutScheduler(jobOperator, jobRepository, payoutJob, CLOCK);

    @Test
    @DisplayName("[#12 결정] 앞 실행이 아직 진행 중이면 이번 회차는 시작하지 않는다")
    void skipsWhenRunning() throws Exception {
        JobExecution running = mock(JobExecution.class);
        when(jobRepository.findRunningJobExecutions(PayoutJobConfig.JOB_NAME)).thenReturn(Set.of(running));

        scheduler.run();

        verify(jobOperator, never()).start(any(Job.class), any(JobParameters.class));
    }

    @Test
    @DisplayName("[POL-18] 진행 중인 실행이 없으면 오늘 날짜와 지금 시각을 인자로 시작한다")
    void startsWithTodayAndNow() throws Exception {
        when(jobRepository.findRunningJobExecutions(PayoutJobConfig.JOB_NAME)).thenReturn(Set.of());
        when(jobOperator.start(eq(payoutJob), any(JobParameters.class))).thenReturn(mock(JobExecution.class));

        scheduler.run();

        ArgumentCaptor<JobParameters> captor = ArgumentCaptor.forClass(JobParameters.class);
        verify(jobOperator).start(eq(payoutJob), captor.capture());
        assertThat(captor.getValue().getLocalDate(PayoutParametersValidator.PAYOUT_DATE)).isEqualTo(LocalDate.of(2026, 12, 16));
        assertThat(captor.getValue().getLocalDateTime(PayoutParametersValidator.REQUESTED_AT))
                .isEqualTo(LocalDateTime.of(2026, 12, 16, 10, 30));
    }
}