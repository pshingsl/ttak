package com.ttak.order.domain;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 판매자별 주문의 발송 규칙 (T-13, 10-2) */
class SellerOrderTest {

    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 12, 9, 10, 0);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);
    private static final String TRACKING = "123456789012";

    @Test
    @DisplayName("[T-13] 결제 완료 주문을 발송하면 SHIPPED, 택배사·송장번호·발송 시각이 기록된다")
    void shipFromPaid() {
        SellerOrder order = inStatus(SellerOrderStatus.PAID);

        order.ship(Courier.CJ, TRACKING, NOW);

        assertThat(order.getStatus()).isEqualTo(SellerOrderStatus.SHIPPED);
        assertThat(order.getCourier()).isEqualTo(Courier.CJ);
        assertThat(order.getTrackingNo()).isEqualTo(TRACKING);
        assertThat(order.getShippedAt()).isEqualTo(NOW);
        assertThat(order.getUpdatedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @EnumSource(value = SellerOrderStatus.class, names = "PAID", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("[T-13] 결제 완료가 아니면(결제 전, 이미 발송, 배송 완료, 취소) 409 SELLER_ORDER_NOT_PAID, 값은 그대로")
    void shipRejectedUnlessPaid(SellerOrderStatus status) {
        SellerOrder order = inStatus(status);

        assertThatThrownBy(() -> order.ship(Courier.CJ, TRACKING, NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SELLER_ORDER_NOT_PAID));
        assertThat(order.getStatus()).isEqualTo(status);
        assertThat(order.getShippedAt()).isNull();
    }

    @Test
    @DisplayName("[10-2 결정] 같은 택배사·송장번호로 발송한 주문만 isShippedWith가 참")
    void isShippedWith() {
        SellerOrder order = inStatus(SellerOrderStatus.PAID);
        assertThat(order.isShippedWith(Courier.CJ, TRACKING)).isFalse();   // 아직 발송 전

        order.ship(Courier.CJ, TRACKING, NOW);

        assertThat(order.isShippedWith(Courier.CJ, TRACKING)).isTrue();
        assertThat(order.isShippedWith(Courier.HANJIN, TRACKING)).isFalse();
        assertThat(order.isShippedWith(Courier.CJ, "123456789013")).isFalse();
    }

    @Test
    @DisplayName("[10-2 결정] 배송 완료 뒤에는 같은 값이어도 isShippedWith가 거짓 (재시도일 수 없음)")
    void notIdempotentAfterDelivered() {
        SellerOrder order = inStatus(SellerOrderStatus.PAID);
        order.ship(Courier.CJ, TRACKING, NOW);
        ReflectionTestUtils.setField(order, "status", SellerOrderStatus.DELIVERED);   // 배송 완료 메서드는 10-3

        assertThat(order.isShippedWith(Courier.CJ, TRACKING)).isFalse();
    }

    /**
     * 원하는 상태의 판매자별 주문. 결제 완료(T-11)는 결제 승인 SQL이 한꺼번에 바꿔서 도메인 메서드가 없다.
     * 그래서 테스트에서는 상태 칸을 직접 넣는다 (MyBatis가 DB에서 읽어 채우는 것과 같은 방식)
     */
    private static SellerOrder inStatus(SellerOrderStatus status) {
        SellerOrder order = SellerOrder.pending(1L, 2L, new SellerAmount(Money.of(10_000), Money.of(3_000)), CREATED);
        ReflectionTestUtils.setField(order, "sellerOrderId", 700L);
        ReflectionTestUtils.setField(order, "status", status);
        return order;
    }
}