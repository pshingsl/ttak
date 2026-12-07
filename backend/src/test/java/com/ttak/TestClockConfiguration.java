package com.ttak;

import com.ttak.common.time.TestClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 통합 테스트에서 진짜 시계 대신 움직일 수 있는 TestClock을 쓰게 한다. @IntegrationTest가 자동으로 붙인다.
 *
 * [왜 모든 통합 테스트에 붙이나]
 * Spring 테스트는 설정이 같은 테스트끼리 앱을 한 번만 띄워 같이 쓴다(컨텍스트 캐시).
 * 시계가 필요한 테스트만 따로 TestClock을 넣으면 설정이 달라져 앱이 하나 더 뜨고,
 * TestcontainersConfiguration이 MySQL 컨테이너도 하나 더 띄운다 (10초 이상 느려짐).
 * 모두가 같은 TestClock을 쓰면 앱도 컨테이너도 하나로 끝난다.
 *
 * [주의] 모든 통합 테스트가 이 시계 하나를 같이 쓴다.
 * 시계를 움직이는(advance) 테스트는 @BeforeEach에서 clock.reset(TestClockConfiguration.START)로 되돌린다.
 * 그래야 다른 테스트가 엉뚱한 시각에서 시작하지 않는다.
 *
 * @Primary: Clock 빈이 두 개(ClockConfig의 진짜 시계, 이것)가 되는데, 주입할 때 이쪽을 먼저 쓰라는 뜻.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestClockConfiguration {

    /** 통합 테스트의 시작 시각 (서울). */
    public static final String START = "2026-12-07T10:00:00";

    @Bean
    @Primary
    public TestClock testClock() {
        return TestClock.at(START);
    }
}