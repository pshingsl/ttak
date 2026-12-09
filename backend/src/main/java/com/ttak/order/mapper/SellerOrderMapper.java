package com.ttak.order.mapper;

import com.ttak.order.domain.SellerOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/** seller_order 테이블 SQL. SQL은 resources/mapper/order/SellerOrderMapper.xml */
@Mapper
public interface SellerOrderMapper {

    /** 저장. 저장 후 sellerOrderId가 채워진다 */
    void insert(SellerOrder sellerOrder);

    /** T-11. 이 결제의 결제 전 판매자별 주문을 모두 결제 완료로. @return 바뀐 행 수 */
    int markPaidByPaymentId(@Param("paymentId") long paymentId, @Param("now") LocalDateTime now);

    /** T-12. 이 결제의 결제 전 판매자별 주문을 모두 취소로. @return 바뀐 행 수 */
    int cancelByPaymentId(@Param("paymentId") long paymentId, @Param("now") LocalDateTime now);
}