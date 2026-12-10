package com.ttak.order.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/** 판매자별 주문 상태의 조회 규칙 (10-1). 전이 규칙(canChangeTo) 테스트는 발송(10-2)에서 추가 */
class SellerOrderStatusTest {

    @Test
    @DisplayName("[10-1] 결제 전(PAYMENT_PENDING)만 판매자 목록의 조건으로 받지 않는다")
    void listableBySeller() {
        assertThat(SellerOrderStatus.PAYMENT_PENDING.isListableBySeller()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = SellerOrderStatus.class, names = "PAYMENT_PENDING", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("[10-1] 결제 완료 뒤의 상태는 모두 판매자 목록의 조건으로 받는다")
    void otherStatusesAreListable(SellerOrderStatus status) {
        assertThat(status.isListableBySeller()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = SellerOrderStatus.class, names = {"PAID", "SHIPPED"})
    @DisplayName("[10-1 결정] 발송에 필요한 동안(결제 완료, 발송)에는 배송지를 보여준다")
    void revealsAddressWhileShipping(SellerOrderStatus status) {
        assertThat(status.revealsShippingAddress()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = SellerOrderStatus.class, names = {"PAYMENT_PENDING", "DELIVERED", "CANCELED"})
    @DisplayName("[10-1 결정] 결제 전, 배송 완료, 취소면 배송지를 숨긴다 (개인정보 최소화)")
    void hidesAddressOtherwise(SellerOrderStatus status) {
        assertThat(status.revealsShippingAddress()).isFalse();
    }
}