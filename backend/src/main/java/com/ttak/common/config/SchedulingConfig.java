package com.ttak.common.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 정해진 시각 실행(@Scheduled)을 켠다. ttak.batch.scheduler-enabled=true일 때만 (테스트에서는 false).
 * 서버는 한 대라는 전제다 (tech-stack.md: 여러 대가 되면 ShedLock 등으로 한 대에서만 돌게 바꾼다)
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "ttak.batch", name = "scheduler-enabled", havingValue = "true")
public class SchedulingConfig {
}