package com.ttak.mockbank;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * 모의 은행 (POL-19, api.md 3.10). 실제 송금은 하지 않고, 계좌번호 끝자리 규칙으로 성공·실패·응답 없음·점검 중을 돌려준다.
 * 정산 서버와 다른 프로세스(별도 컨테이너)로 띄워서, 응답 없음 같은 외부 장애를 실제 네트워크로 재현한다.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class MockBankApplication {

    public static void main(String[] args) {
        SpringApplication.run(MockBankApplication.class, args);
    }
}