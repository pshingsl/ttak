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
    private static final DeliveryPolicy POLICY = new DeliveryPolicy(1, 7);
    private static final LocalDateTime ONE_DAY_LATER = NOW.plusDays(1);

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

    // =================================================================
    // 배송 완료 (T-14, 10-3)
    // =================================================================

    @Test
    @DisplayName("[T-14] 판매자: 발송 24시간 뒤 배송 완료하면 DELIVERED, 완료 시각과 처리자(SELLER)가 기록된다")
    void deliverBySeller() {
        SellerOrder order = shipped();

        order.deliverBySeller(ONE_DAY_LATER, POLICY);

        assertThat(order.getStatus()).isEqualTo(SellerOrderStatus.DELIVERED);
        assertThat(order.getDeliveredAt()).isEqualTo(ONE_DAY_LATER);
        assertThat(order.getDeliveredByType()).isEqualTo(DeliveredByType.SELLER);
        assertThat(order.isDelivered()).isTrue();
    }

    @Test
    @DisplayName("[POL-09] 판매자: 발송 24시간 전이면 409 DELIVERY_TOO_EARLY, 상태는 그대로")
    void sellerTooEarly() {
        SellerOrder order = shipped();

        assertError(() -> order.deliverBySeller(ONE_DAY_LATER.minusSeconds(1), POLICY), ErrorCode.DELIVERY_TOO_EARLY);
        assertThat(order.getStatus()).isEqualTo(SellerOrderStatus.SHIPPED);
        assertThat(order.getDeliveredAt()).isNull();
    }

    @Test
    @DisplayName("[T-14, E-05] 관리자: 발송 직후에도 바로 배송 완료, 처리자는 ADMIN")
    void deliverByAdmin() {
        SellerOrder order = shipped();

        order.deliverByAdmin(NOW.plusMinutes(1));

        assertThat(order.getStatus()).isEqualTo(SellerOrderStatus.DELIVERED);
        assertThat(order.getDeliveredByType()).isEqualTo(DeliveredByType.ADMIN);
    }

    @ParameterizedTest
    @EnumSource(value = SellerOrderStatus.class, names = "SHIPPED", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("[T-14] 발송 상태가 아니면 판매자·관리자 모두 409 SELLER_ORDER_NOT_SHIPPED (시간 검사보다 먼저)")
    void deliverRequiresShipped(SellerOrderStatus status) {
        SellerOrder bySeller = inStatus(status);
        SellerOrder byAdmin = inStatus(status);

        assertError(() -> bySeller.deliverBySeller(ONE_DAY_LATER, POLICY), ErrorCode.SELLER_ORDER_NOT_SHIPPED);
        assertError(() -> byAdmin.deliverByAdmin(ONE_DAY_LATER), ErrorCode.SELLER_ORDER_NOT_SHIPPED);
        assertThat(bySeller.getStatus()).isEqualTo(status);
    }

    private static SellerOrder shipped() {
        SellerOrder order = inStatus(SellerOrderStatus.PAID);
        order.ship(Courier.CJ, TRACKING, NOW);
        return order;
    }

    private static void assertError(Runnable action, ErrorCode expected) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(expected));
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