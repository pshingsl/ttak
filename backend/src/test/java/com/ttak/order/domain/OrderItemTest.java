package com.ttak.order.domain;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Constructor;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 주문 상품의 구매자 확정 (T-21, 10-4) */
class OrderItemTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);

    @Test
    @DisplayName("[T-21, POL-09] 배송 완료된 주문의 상품을 확정하면 CONFIRMED, 확정 시각 = 처리 시각 = 지금, MANUAL")
    void confirmManually() {
        OrderItem item = inStatus(OrderItemStatus.ORDERED);

        item.confirmManually(SellerOrderStatus.DELIVERED, NOW);

        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.CONFIRMED);
        assertThat(item.getConfirmedAt()).isEqualTo(NOW);
        assertThat(item.getConfirmProcessedAt()).isEqualTo(NOW);
        assertThat(item.getConfirmType()).isEqualTo(ConfirmType.MANUAL);
        assertThat(item.isConfirmed()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = SellerOrderStatus.class, names = "DELIVERED", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("[FR-CNF-01] 판매자별 주문이 배송 완료가 아니면 409 ORDER_ITEM_NOT_DELIVERED, 상태는 그대로")
    void requiresDelivered(SellerOrderStatus sellerOrderStatus) {
        OrderItem item = inStatus(OrderItemStatus.ORDERED);

        assertThatThrownBy(() -> item.confirmManually(sellerOrderStatus, NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_ITEM_NOT_DELIVERED));
        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.ORDERED);
        assertThat(item.getConfirmedAt()).isNull();
    }

    @ParameterizedTest
    @EnumSource(value = OrderItemStatus.class, names = {"REFUND_REQUESTED", "REFUNDED"})
    @DisplayName("[P2 대비] 환불 요청 중·환불된 상품은 409 ORDER_ITEM_REFUND_IN_PROGRESS")
    void rejectsRefunding(OrderItemStatus status) {
        OrderItem item = inStatus(status);

        assertThatThrownBy(() -> item.confirmManually(SellerOrderStatus.DELIVERED, NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_ITEM_REFUND_IN_PROGRESS));
    }

    // =================================================================
    // 자동 확정 (T-22, 10-5)
    // =================================================================

    private static final LocalDateTime AUTO_AT = LocalDateTime.of(2026, 12, 18, 0, 0);
    private static final LocalDateTime PROCESSED_AT = LocalDateTime.of(2026, 12, 18, 0, 10);

    @Test
    @DisplayName("[FR-CNF-02] 자동 확정 대상: ORDERED이고 자동 확정 시각 ≤ 기준 시각 (같은 시각 포함, 1초 앞 기준이면 아님)")
    void autoConfirmable() {
        OrderItem item = inStatus(OrderItemStatus.ORDERED);
        ReflectionTestUtils.setField(item, "autoConfirmAt", AUTO_AT);

        assertThat(item.isAutoConfirmableAt(AUTO_AT)).isTrue();
        assertThat(item.isAutoConfirmableAt(AUTO_AT.plusDays(1))).isTrue();   // 배치가 하루 늦어도 대상
        assertThat(item.isAutoConfirmableAt(AUTO_AT.minusSeconds(1))).isFalse();
    }

    @Test
    @DisplayName("[T-22] 이미 확정됐거나 자동 확정 시각이 없으면(배송 완료 전) 대상이 아니다")
    void notAutoConfirmable() {
        OrderItem confirmed = inStatus(OrderItemStatus.CONFIRMED);
        ReflectionTestUtils.setField(confirmed, "autoConfirmAt", AUTO_AT);
        OrderItem notDelivered = inStatus(OrderItemStatus.ORDERED);

        assertThat(confirmed.isAutoConfirmableAt(AUTO_AT)).isFalse();
        assertThat(notDelivered.isAutoConfirmableAt(AUTO_AT)).isFalse();
    }

    @Test
    @DisplayName("[FR-CNF-03, POL-09] 자동 확정: 확정 시각 = 자동 확정 시각(규칙상), 처리 시각은 따로, AUTO")
    void confirmAutomatically() {
        OrderItem item = inStatus(OrderItemStatus.ORDERED);
        ReflectionTestUtils.setField(item, "autoConfirmAt", AUTO_AT);

        item.confirmAutomatically(SellerOrderStatus.DELIVERED, PROCESSED_AT);

        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.CONFIRMED);
        assertThat(item.getConfirmedAt()).isEqualTo(AUTO_AT);              // 배치가 10분 늦게 돌아도 00:00
        assertThat(item.getConfirmProcessedAt()).isEqualTo(PROCESSED_AT);
        assertThat(item.getConfirmType()).isEqualTo(ConfirmType.AUTO);
    }

    @Test
    @DisplayName("[T-22] 판매자별 주문이 배송 완료가 아니면 409 ORDER_ITEM_NOT_DELIVERED (데이터가 어긋난 경우), 상태는 그대로")
    void autoRequiresDelivered() {
        OrderItem item = inStatus(OrderItemStatus.ORDERED);
        ReflectionTestUtils.setField(item, "autoConfirmAt", AUTO_AT);

        assertThatThrownBy(() -> item.confirmAutomatically(SellerOrderStatus.SHIPPED, PROCESSED_AT))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.ORDER_ITEM_NOT_DELIVERED));
        assertThat(item.getStatus()).isEqualTo(OrderItemStatus.ORDERED);
    }

    /**
     * DB에서 읽은 주문 상품처럼 만든다. MyBatis처럼 private 기본 생성자로 만들고 칸을 직접 넣는다
     * (확정 규칙에 필요한 ID와 상태만)
     */
    private static OrderItem inStatus(OrderItemStatus status) {
        try {
            Constructor<OrderItem> constructor = OrderItem.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            OrderItem item = constructor.newInstance();
            ReflectionTestUtils.setField(item, "orderItemId", 900L);
            ReflectionTestUtils.setField(item, "status", status);
            return item;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}