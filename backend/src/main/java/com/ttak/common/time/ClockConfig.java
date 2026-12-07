package com.ttak.common.time;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;

/**
 * 서비스 전체가 쓰는 시계 (POL-13).
 *
 * Clock.tick(시계, 1초): 원래 시계의 시각을 1초 단위로 "버려서" 돌려준다.
 *   10:00:00.600 → 10:00:00
 * 이유: DB의 DATETIME은 초까지만 저장하는데, MySQL은 소수점 아래를 버리지 않고 "반올림"한다.
 *   10:00:00.600을 저장하면 10:00:01이 되어, 객체의 시각과 DB의 시각이 달라진다.
 *   일요일 23:59:59.700이 월요일 00:00:00으로 저장되면 정산 주가 바뀐다 (정산 기간 경계).
 *   시계가 처음부터 초 단위로 주면 반올림할 게 없다.
 */
@Configuration
public class ClockConfig {

    public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Bean
    public Clock clock() {
        return Clock.tick(Clock.system(SEOUL), Duration.ofSeconds(1));
    }
}
