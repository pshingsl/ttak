package com.ttak.order.mapper;

import com.ttak.order.domain.OrderItem;
import org.apache.ibatis.annotations.Mapper;

/** order_item 테이블 SQL. SQL은 resources/mapper/order/OrderItemMapper.xml */
@Mapper
public interface OrderItemMapper {

    /** 저장. 저장 후 orderItemId가 채워진다 */
    void insert(OrderItem orderItem);
}