package com.ttak.common.mybatis;


import com.ttak.common.money.FeeRate;
import com.ttak.common.money.Money;
import com.ttak.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MybatisTypeHandlerIntegrationTest {

    @Autowired
    private TypeHandlerProbeMapper mapper;

    @Test
    @DisplayName("[3장] Money가 실제 MySQL을 거쳐 같은 값으로 돌아온다")
    void moneyRoundTrip() {
        assertThat(mapper.echoMoney(Money.of(15_000))).isEqualTo(Money.of(15_000));
    }

    @Test
    @DisplayName("[3장] 음수 금액(환불 차감, 이월)도 실제 MySQL을 거쳐 같은 값으로 돌아온다")
    void negativeMoneyRoundTrip() {
        assertThat(mapper.echoMoney(Money.of(-15_000))).isEqualTo(Money.of(-15_000));
    }

    @Test
    @DisplayName("[3장] 실제 MySQL의 NULL은 null로 읽힌다")
    void nullRoundTrip() {
        assertThat(mapper.nullMoney()).isNull();
    }

    @Test
    @DisplayName("[POL-03] FeeRate가 실제 MySQL을 거쳐 같은 값으로 돌아온다")
    void feeRateRoundTrip() {
        assertThat(mapper.echoFeeRate(FeeRate.ofBasisPoints(1_080)))
                .isEqualTo(FeeRate.ofBasisPoints(1_080));
    }
}