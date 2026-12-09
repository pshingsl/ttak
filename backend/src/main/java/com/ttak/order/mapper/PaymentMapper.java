package com.ttak.order.mapper;

import com.ttak.order.domain.Payment;
import org.apache.ibatis.annotations.Mapper;

/** payment 테이블 SQL. SQL은 resources/mapper/order/PaymentMapper.xml */
@Mapper
public interface PaymentMapper {

    /** 저장. 저장 후 paymentId가 채워진다 */
    void insert(Payment payment);
}