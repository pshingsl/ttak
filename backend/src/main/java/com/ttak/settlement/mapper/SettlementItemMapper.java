package com.ttak.settlement.mapper;

import com.ttak.settlement.domain.SettlementItem;
import org.apache.ibatis.annotations.Mapper;

/** settlement_item 테이블 SQL. SQL은 resources/mapper/settlement/SettlementItemMapper.xml. 금액을 고치는 UPDATE는 두지 않는다 */
@Mapper
public interface SettlementItemMapper {

    /** 판매 항목 저장. 같은 주문 상품의 판매 항목이 이미 있으면 uk_settlement_item_order_item_type 위반 (예외) */
    void insertSale(SettlementItem item);

    /**
     * 배송비 항목 저장. 같은 판매자별 주문의 배송비 항목이 이미 있으면 아무것도 하지 않는다 (POL-07).
     * 몇 행이 바뀌었는지는 돌려주지 않는다: MySQL 드라이버 기본 설정에서는 "이미 있음"도 1로 와서 믿을 수 없다
     */
    void insertShippingFeeIfAbsent(SettlementItem item);
}