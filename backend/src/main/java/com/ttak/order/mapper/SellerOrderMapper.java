package com.ttak.order.mapper;

import com.ttak.order.domain.PaymentStatus;
import com.ttak.order.domain.SellerOrder;
import com.ttak.order.domain.SellerOrderStatus;
import com.ttak.order.dto.SellerOrderRow;
import com.ttak.order.dto.SellerOrderSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * seller_order 테이블 SQL. SQL은 resources/mapper/order/SellerOrderMapper.xml
 */
@Mapper
public interface SellerOrderMapper {

    /**
     * 저장. 저장 후 sellerOrderId가 채워진다
     */
    void insert(SellerOrder sellerOrder);

    /**
     * T-11. 이 결제의 결제 전 판매자별 주문을 모두 결제 완료로. @return 바뀐 행 수
     */
    int markPaidByPaymentId(@Param("paymentId") long paymentId, @Param("now") LocalDateTime now);

    /**
     * T-12. 이 결제의 결제 전 판매자별 주문을 모두 취소로. @return 바뀐 행 수
     */
    int cancelByPaymentId(@Param("paymentId") long paymentId, @Param("now") LocalDateTime now);

    /**
     * 주문 상세의 판매자별 주문들 (지금 상호 포함). 만든 순서대로
     */
    List<SellerOrderRow> findDetailsByPaymentId(@Param("paymentId") long paymentId);


    /**
     * 판매자 주문 목록 (api.md 4.9-1). 최신순.
     *
     * @param status          null이면 모든 상태
     * @param paymentStatuses 보이는 결제 상태 (PaymentStatus.visibleToBuyer(): 결제된 주문만)
     */
    List<SellerOrderSummaryRow> findSellerOrders(@Param("sellerId") long sellerId,
                                                 @Param("status") SellerOrderStatus status,
                                                 @Param("paymentStatuses") List<PaymentStatus> paymentStatuses,
                                                 @Param("size") int size,
                                                 @Param("offset") long offset);

    /**
     * 내 판매자별 주문을 읽으면서 그 행을 잠근다 (SELECT ... FOR UPDATE). 트랜잭션이 끝날 때까지
     * 같은 주문의 다른 발송 요청은 기다린다. 남의 주문이면 비어 있다 (404, api.md 1.4)
     */
    Optional<SellerOrder> findByIdAndSellerIdForUpdate(@Param("sellerOrderId") long sellerOrderId,
                                                       @Param("sellerId") long sellerId);

    /**
     * T-13 발송. 결제 완료(PAID)인 행만 바뀐다. @return 바뀐 행 수 (0이면 이미 다른 상태)
     */
    int ship(SellerOrder sellerOrder);


    /** 관리자용: 판매자 조건 없이 읽으면서 잠근다 (관리자는 모든 주문을 처리할 수 있음) */
    Optional<SellerOrder> findByIdForUpdate(@Param("sellerOrderId") long sellerOrderId);

    /** T-14 배송 완료. 발송(SHIPPED)인 행만 바뀐다. @return 바뀐 행 수 */
    int deliver(SellerOrder sellerOrder);

    /**
     * 위 목록의 전체 건수 (같은 조건)
     */
    long countSellerOrders(@Param("sellerId") long sellerId,
                           @Param("status") SellerOrderStatus status,
                           @Param("paymentStatuses") List<PaymentStatus> paymentStatuses);
}