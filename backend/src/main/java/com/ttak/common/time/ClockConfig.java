package com.ttak.common.time;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * 서비스 전체가 쓰는 시계. 시간대는 아시아/서울 (POL-13)
 * 현재 시각은 LocalDateTime.now()가 아닌 LocalDateTime.now(clock)으로 구한다(conventions.md 4장).
 * 테스트에서는 이 빈을 고정된 시계로 바꿔서, 자정과 마감 같은 경계 시각을 마음대로 만든다.
 */
@Configuration
public class ClockConfig {

    public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock clock() {
        return Clock.system(SEOUL);
    }
}
