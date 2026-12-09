package com.ttak;

import com.ttak.order.client.FakePgClient;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 통합 테스트에서 진짜 Toss 대신 FakePgClient를 쓰게 한다. @IntegrationTest가 자동으로 붙인다.
 * TestClockConfiguration과 같은 이유로 모든 통합 테스트에 붙인다: 설정이 같아야 앱·MySQL 컨테이너를 하나만 띄운다.
 *
 * @Primary: PgClient 빈이 둘(TossPaymentsClient, 이것)이 되는데, PgClient를 주입할 때 이쪽을 쓰라는 뜻.
 * TossPaymentsClient도 만들어지지만(가짜 키로), 아무도 부르지 않는다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestPgConfiguration {

    @Bean
    @Primary
    public FakePgClient fakePgClient() {
        return new FakePgClient();
    }
}