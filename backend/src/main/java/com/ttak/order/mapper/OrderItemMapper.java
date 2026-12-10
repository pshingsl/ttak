package com.ttak.order.mapper;

import com.ttak.order.domain.OrderItem;
import com.ttak.order.dto.OrderItemRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/** order_item 테이블 SQL. SQL은 resources/mapper/order/OrderItemMapper.xml */
@Mapper
public interface OrderItemMapper {

    /** 저장. 저장 후 orderItemId가 채워진다 */
    void insert(OrderItem orderItem);

    /** 주문 상세의 주문 상품들. order_item_id 순서 (첫 줄 = 주문명의 첫 상품) */
    List<OrderItemRow> findByPaymentId(@Param("paymentId") long paymentId);


    /**
     * 판매자 주문 목록 한 쪽(최대 100건)의 주문 상품을 한 번에 (N+1 방지). order_item_id 순서.
     * sellerOrderIds가 비어 있으면 IN ()이 SQL 문법 에러라 부르지 않는다 (서비스가 확인)
     */
    List<OrderItemRow> findBySellerOrderIds(@Param("sellerOrderIds") List<Long> sellerOrderIds);


    /**
     * 배송 완료(T-14)와 같은 트랜잭션에서, 이 판매자별 주문의 주문 상품에 자동 구매 확정 예정 시각을 넣는다 (POL-09).
     * 주문됨(ORDERED)이고 아직 시각이 없는 상품만. @return 바뀐 행 수
     */
    int scheduleAutoConfirm(@Param("sellerOrderId") long sellerOrderId,
                            @Param("autoConfirmAt") LocalDateTime autoConfirmAt,
                            @Param("now") LocalDateTime now);

    /** 이 판매자별 주문의 자동 구매 확정 예정 시각 (배송 완료를 다시 요청했을 때 처음 값을 돌려주려고). 없으면 null */
    LocalDateTime findAutoConfirmAt(@Param("sellerOrderId") long sellerOrderId);
}