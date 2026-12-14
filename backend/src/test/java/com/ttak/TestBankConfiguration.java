package com.ttak;

import com.ttak.payout.client.FakeBankClient;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * 통합 테스트에서 진짜 모의 은행(HTTP) 대신 FakeBankClient를 쓰게 한다. @IntegrationTest가 자동으로 붙인다.
 * TestPgConfiguration과 같은 방식·같은 이유 (모든 통합 테스트가 같은 설정 → 앱·MySQL 컨테이너 하나)
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestBankConfiguration {

    @Bean
    @Primary
    public FakeBankClient fakeBankClient() {
        return new FakeBankClient();
    }
}