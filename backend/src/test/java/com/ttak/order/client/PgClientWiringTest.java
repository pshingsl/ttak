package com.ttak.order.client;

import com.ttak.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class PgClientWiringTest {

    @Autowired private PgClient pgClient;

    @Test
    @DisplayName("[16장 test 프로필] 통합 테스트에서 PgClient는 가짜다 (진짜 Toss를 부르지 않는다)")
    void integrationTestsUseFake() {
        assertThat(pgClient).isInstanceOf(FakePgClient.class);
    }
}