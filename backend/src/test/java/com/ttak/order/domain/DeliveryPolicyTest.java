package com.ttak.order.domain;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 배송 완료 규칙 (POL-09). 설정값과 같은 1일, 7일로 확인한다 */
class DeliveryPolicyTest {

    private final DeliveryPolicy policy = new DeliveryPolicy(1, 7);

    @ParameterizedTest(name = "{0} 배송 완료 → {1}")
    @CsvSource({
            "2026-11-26T00:00:00, 2026-12-03T00:00:00",   // POL-09 표 그대로
            "2026-11-26T15:00:00, 2026-12-03T00:00:00",
            "2026-11-26T23:59:59, 2026-12-03T00:00:00",
            "2026-12-28T10:00:00, 2027-01-04T00:00:00",   // 해가 바뀌는 경우
            "2027-02-25T10:00:00, 2027-03-04T00:00:00"    // 2월 (28일까지)
    })
    @DisplayName("[POL-09] 자동 구매 확정 = 배송 완료 날짜 + 7일의 00:00 (시각은 버림)")
    void autoConfirmAt(LocalDateTime deliveredAt, LocalDateTime expected) {
        assertThat(policy.autoConfirmAt(deliveredAt)).isEqualTo(expected);
    }

    @Test
    @DisplayName("[POL-09, 10-3 결정] 판매자는 발송 후 24시간부터: 1초 전은 409 DELIVERY_TOO_EARLY, 정각은 가능")
    void sellerMustWait24Hours() {
        LocalDateTime shippedAt = LocalDateTime.of(2026, 12, 10, 9, 0, 0);

        assertThatThrownBy(() -> policy.checkSellerCanDeliver(shippedAt, LocalDateTime.of(2026, 12, 11, 8, 59, 59)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.DELIVERY_TOO_EARLY));
        assertThatNoException().isThrownBy(
                () -> policy.checkSellerCanDeliver(shippedAt, LocalDateTime.of(2026, 12, 11, 9, 0, 0)));
    }

    @Test
    @DisplayName("[10-3 결정] 밤 23:59 발송 후 다음 날 00:00에는 아직 안 된다 (날짜가 아니라 24시간)")
    void notCalendarDay() {
        LocalDateTime shippedAt = LocalDateTime.of(2026, 12, 10, 23, 59, 0);

        assertThatThrownBy(() -> policy.checkSellerCanDeliver(shippedAt, LocalDateTime.of(2026, 12, 11, 0, 0, 0)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("설정값이 0일이면 발송 직후에도 가능, 음수·자동 확정 0일은 만들 수 없다 (서버 시작 실패)")
    void configurationValues() {
        LocalDateTime shippedAt = LocalDateTime.of(2026, 12, 10, 9, 0, 0);
        assertThatNoException().isThrownBy(() -> new DeliveryPolicy(0, 7).checkSellerCanDeliver(shippedAt, shippedAt));

        assertThatThrownBy(() -> new DeliveryPolicy(-1, 7)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DeliveryPolicy(1, 0)).isInstanceOf(IllegalArgumentException.class);
    }
}