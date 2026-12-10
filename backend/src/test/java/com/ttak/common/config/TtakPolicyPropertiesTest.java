package com.ttak.common.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

public class TtakPolicyPropertiesTest {

    private static final String[] VALID_VALUES = {
            "ttak.policy.settlement-cycle=WEEKLY",
            "ttak.policy.auto-confirm-days=7",
            "ttak.policy.delivery-min-days-after-ship=1",
            "ttak.policy.payout-max-attempts=3",
            "ttak.policy.fee-vat-rate-bps=0",
            "ttak.policy.fee-rate-max-bps=3000",
            "ttak.policy.fee-rate-confirm-threshold-bps=500",
            "ttak.policy.cart-max-items=100"
    };

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class);

    @EnableConfigurationProperties(TtakPolicyProperties.class)
    static class TestConfig {
    }

    @Test
    @DisplayName("[16장] 설정 파일의 정책 값을 읽는다")
    void bindsPolicyValues() {
        runner.withPropertyValues(VALID_VALUES).run(context -> {
            assertThat(context).hasNotFailed();

            TtakPolicyProperties policy = context.getBean(TtakPolicyProperties.class);
            assertThat(policy.settlementCycle()).isEqualTo(SettlementCycle.WEEKLY);
            assertThat(policy.autoConfirmDays()).isEqualTo(7);
            assertThat(policy.feeRateMaxBps()).isEqualTo(3000);
            assertThat(policy.feeVatRateBps()).isZero();
        });
    }

    @Test
    @DisplayName("[16장] 정책 값을 빠뜨리면 서버가 켜지지 않는다")
    void failsWhenValueIsMissing() {
        runner.withPropertyValues(
                "ttak.policy.settlement-cycle=WEEKLY",
                "ttak.policy.auto-confirm-days=7",
                // delivery-min-days-after-ship 빠뜨림: int였다면 조용히 0이 됐을 값
                "ttak.policy.payout-max-attempts=3",
                "ttak.policy.fee-vat-rate-bps=0",
                "ttak.policy.fee-rate-max-bps=3000",
                "ttak.policy.fee-rate-confirm-threshold-bps=500",
                "ttak.policy.cart-max-items=100"
        ).run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest(name = "{0}={1}")
    @CsvSource({
            "auto-confirm-days, 0",
            "delivery-min-days-after-ship, -1",
            "payout-max-attempts, 0",
            "fee-vat-rate-bps, -1",
            "fee-vat-rate-bps, 10001",
            "fee-rate-max-bps, 0",
            "fee-rate-max-bps, 10001",
            "fee-rate-confirm-threshold-bps, 0",
            "cart-max-items, 0",
            "settlement-cycle, MONTHLY"
    })
    @DisplayName("[16장] 범위를 벗어난 값이나 없는 주기 이름이면 서버가 켜지지 않는다")
    void failsWhenValueIsInvalid(String key, String value) {
        runner.withPropertyValues(VALID_VALUES)
                .withPropertyValues("ttak.policy." + key + "=" + value)
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("[POL-09] 발송 후 배송 완료까지 최소 일수는 0일도 허용한다")
    void zeroDeliveryMinDaysIsValid() {
        runner.withPropertyValues(VALID_VALUES)
                .withPropertyValues("ttak.policy.delivery-min-days-after-ship=0")
                .run(context -> assertThat(context).hasNotFailed());
    }
}
