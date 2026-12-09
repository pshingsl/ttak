package com.ttak.order.mapper;

import com.ttak.order.domain.SellerOrder;
import org.apache.ibatis.annotations.Mapper;

/** seller_order 테이블 SQL. SQL은 resources/mapper/order/SellerOrderMapper.xml */
@Mapper
public interface SellerOrderMapper {

    /** 저장. 저장 후 sellerOrderId가 채워진다 */
    void insert(SellerOrder sellerOrder);
}