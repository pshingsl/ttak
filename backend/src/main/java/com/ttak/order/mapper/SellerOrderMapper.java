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

/** seller_order 테이블 SQL. SQL은 resources/mapper/order/SellerOrderMapper.xml */
@Mapper
public interface SellerOrderMapper {

    /** 저장. 저장 후 sellerOrderId가 채워진다 */
    void insert(SellerOrder sellerOrder);

    /** T-11. 이 결제의 결제 전 판매자별 주문을 모두 결제 완료로. @return 바뀐 행 수 */
    int markPaidByPaymentId(@Param("paymentId") long paymentId, @Param("now") LocalDateTime now);

    /** T-12. 이 결제의 결제 전 판매자별 주문을 모두 취소로. @return 바뀐 행 수 */
    int cancelByPaymentId(@Param("paymentId") long paymentId, @Param("now") LocalDateTime now);

    /** 주문 상세의 판매자별 주문들 (지금 상호 포함). 만든 순서대로 */
    List<SellerOrderRow> findDetailsByPaymentId(@Param("paymentId") long paymentId);


    /**
     * 판매자 주문 목록 (api.md 4.9-1). 최신순.
     * @param status          null이면 모든 상태
     * @param paymentStatuses 보이는 결제 상태 (PaymentStatus.visibleToBuyer(): 결제된 주문만)
     */
    List<SellerOrderSummaryRow> findSellerOrders(@Param("sellerId") long sellerId,
                                                 @Param("status") SellerOrderStatus status,
                                                 @Param("paymentStatuses") List<PaymentStatus> paymentStatuses,
                                                 @Param("size") int size,
                                                 @Param("offset") long offset);

    /** 위 목록의 전체 건수 (같은 조건) */
    long countSellerOrders(@Param("sellerId") long sellerId,
                           @Param("status") SellerOrderStatus status,
                           @Param("paymentStatuses") List<PaymentStatus> paymentStatuses);
}