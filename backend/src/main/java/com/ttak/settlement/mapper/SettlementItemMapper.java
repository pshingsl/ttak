package com.ttak.settlement.mapper;

import com.ttak.settlement.domain.SettlementItem;
import com.ttak.settlement.dto.SettlementItemRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;
import java.util.List;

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


    /**
     * 1차 확정 대상 판매자 (POL-16): 정산 대기(PAYABLE)이고 정산 기준 시각이 마감 이전인 항목을 가진 판매자.
     * afterSellerId보다 큰 판매자를 순서대로 limit명 (마지막 판매자 다음부터 읽기, conventions.md 17장)
     */
    List<Long> findPayableSellerIds(@Param("cutoff") LocalDateTime cutoff, @Param("afterSellerId") long afterSellerId,
                                    @Param("limit") int limit);

    /**
     * 판매자의 정산 대기 항목 중 마감 이전 것을 읽으면서 잠근다 (FOR UPDATE).
     * 같은 항목을 다른 실행(1차 확정 두 번)이나 관리자 환불(T-32, P2)이 동시에 가져가지 못하게 한다
     */
    List<SettlementItem> findPayableForUpdate(@Param("sellerId") long sellerId, @Param("cutoff") LocalDateTime cutoff);

    /**
     * T-31: 항목들을 정산에 넣는다 (PAYABLE → SETTLED). 아직 PAYABLE인 행만 바뀐다.
     * @return 바뀐 행 수 (넘긴 ID 수와 같아야 한다)
     */
    int assignToSettlement(@Param("settlementItemIds") List<Long> settlementItemIds,
                           @Param("settlementId") long settlementId, @Param("now") LocalDateTime now);


    // =================================================================
    // 조회 (11-3, FR-STL-10)
    // =================================================================

    /** 정산에 들어간 항목 (정산 상세). 정산 기준 시각 순서, 같으면 항목 ID 순서 */
    List<SettlementItemRow> findRowsBySettlement(@Param("settlementId") long settlementId,
                                                 @Param("sellerId") long sellerId);

    /** 판매자의 정산 대기(PAYABLE) 항목 정산 금액 합계. 없으면 0 (POL-22 잔액·미수금 계산의 재료) */
    long sumPayableSettleAmount(@Param("sellerId") long sellerId);
}