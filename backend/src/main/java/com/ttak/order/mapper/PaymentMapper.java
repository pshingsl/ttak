package com.ttak.order.mapper;

import com.ttak.order.domain.Payment;
import com.ttak.order.domain.PaymentStatus;
import com.ttak.order.dto.OrderSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

/** payment 테이블 SQL. SQL은 resources/mapper/order/PaymentMapper.xml */
@Mapper
public interface PaymentMapper {

    /** 저장. 저장 후 paymentId가 채워진다 */
    void insert(Payment payment);

    /** 내 결제를 주문번호로 (uk_payment_order_no). 남의 것이면 빈 값 → 404 */
    Optional<Payment> findByOrderNoAndMemberId(@Param("orderNo") String orderNo, @Param("memberId") long memberId);

    Optional<Payment> findById(@Param("paymentId") long paymentId);

    /** 키 저장. 결제 대기이고 키가 없을 때만. @return 0이면 다른 요청이 먼저 바꿈 */
    int attachPaymentKey(Payment payment);

    /** T-02. 결제 대기이고 키가 있을 때만. @return 0이면 다른 요청이 먼저 바꿈 */
    int approve(Payment payment);

    /** T-03. 결제 대기일 때만. @return 0이면 다른 요청이 먼저 바꿈 */
    int fail(Payment payment);

    /** 내 결제 하나 (주문 상세). 남의 것이면 빈 값 */
    Optional<Payment> findByIdAndMemberId(@Param("paymentId") long paymentId, @Param("memberId") long memberId);

    /** 내 주문 목록 (api.md 4.8-1). statuses = PaymentStatus.visibleToBuyer() */
    List<OrderSummaryRow> findBuyerOrders(@Param("memberId") long memberId,
                                          @Param("statuses") List<PaymentStatus> statuses,
                                          @Param("size") int size,
                                          @Param("offset") long offset);

    long countBuyerOrders(@Param("memberId") long memberId, @Param("statuses") List<PaymentStatus> statuses);
}