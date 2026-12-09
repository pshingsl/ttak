package com.ttak.order.service;

import com.ttak.IntegrationTest;
import com.ttak.TestClockConfiguration;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.order.client.FakePgClient;
import com.ttak.order.dto.OrderCreateRequest;
import com.ttak.order.dto.OrderCreateResponse;
import com.ttak.order.dto.PaymentConfirmRequest;
import com.ttak.order.dto.ShippingAddressRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 거절 처리가 "커밋"되는지 (conventions.md 6장: 예외를 던지면서도 DB 변경은 남아야 하는 경우).
 * @Transactional을 붙이지 않는다: 붙이면 롤백돼야 할 변경도 같은 연결에서 보여서 실수를 잡지 못한다.
 * 그래서 만든 데이터를 @AfterEach에서 직접 지운다 (외래 키 순서: 자식부터).
 */
@IntegrationTest
class PaymentConfirmCommitTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private TestClock clock;
    @Autowired private FakePgClient pg;
    @Autowired private OrderService orderService;
    @Autowired private PaymentConfirmService paymentConfirmService;

    private long buyerId;
    private long sellerId;
    private long sellerMemberId;
    private OrderCreateResponse order;

    @BeforeEach
    void setUp() {
        clock.reset(TestClockConfiguration.START);
        pg.reset();
        OrderTestData data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("paycommitbuyer01");
        sellerId = data.seller("paycommitseller01", "8282828201");
        sellerMemberId = data.memberIdOfSeller(sellerId);
        long cartItemId = data.cartItem(buyerId, data.product(sellerId), 1);
        order = orderService.create(buyerId, new OrderCreateRequest(List.of(cartItemId),
                new ShippingAddressRequest("홍길동", "01000000000", "01234", "서울시 테스트구 가짜로 1", null)));
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("""
                DELETE oi FROM order_item oi
                JOIN seller_order so ON so.seller_order_id = oi.seller_order_id
                JOIN payment p ON p.payment_id = so.payment_id
                WHERE p.member_id = ?""", buyerId);
        jdbcTemplate.update("""
                DELETE so FROM seller_order so JOIN payment p ON p.payment_id = so.payment_id
                WHERE p.member_id = ?""", buyerId);
        jdbcTemplate.update("DELETE FROM payment WHERE member_id = ?", buyerId);
        jdbcTemplate.update("DELETE FROM cart_item WHERE member_id = ?", buyerId);
        jdbcTemplate.update("DELETE FROM product WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM seller WHERE seller_id = ?", sellerId);
        jdbcTemplate.update("DELETE FROM member WHERE member_id IN (?, ?)", buyerId, sellerMemberId);
    }

    @Test
    @DisplayName("[6장, T-03] Toss가 거절하면 502를 던지면서도 결제 FAILED·판매자별 주문 CANCELED는 커밋돼 있다")
    void rejectionIsCommitted() {
        pg.willReject("REJECT_CARD_COMPANY");

        assertThatThrownBy(() -> paymentConfirmService.confirm(buyerId,
                new PaymentConfirmRequest(order.orderNo(), "tgen_commit_key", order.totalAmount())))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.PG_APPROVAL_FAILED));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM payment WHERE payment_id = ?", String.class, order.paymentId()))
                .isEqualTo("FAILED");
        assertThat(jdbcTemplate.queryForList(
                "SELECT status FROM seller_order WHERE payment_id = ?", String.class, order.paymentId()))
                .containsOnly("CANCELED");
    }
}