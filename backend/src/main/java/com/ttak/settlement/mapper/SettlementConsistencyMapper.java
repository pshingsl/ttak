package com.ttak.settlement.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 정합성 점검 쿼리 (requirements.md NFR-INT-02 ~ 04). SQL은 resources/mapper/settlement/SettlementConsistencyMapper.xml.xml.
 * 정산 기간 하나만 본다 (11-4 결정). 틀린 것의 ID를 limit개까지 돌려준다 (로그에 남길 만큼만).
 *
 * [다른 기능의 테이블을 읽는 이유] 점검은 "정산·지급·주문이 서로 맞는가"를 보는 것이라 여러 테이블을 한 번에 봐야 한다.
 * 읽기만 하고, 각 기능의 서비스로 나눠 읽으면 같은 시점의 값을 비교할 수 없다
 */
@Mapper
public interface SettlementConsistencyMapper {

    /** NFR-INT-04: 정산 합계(지급 금액·판매·수수료·부가세·조정·이월)가 들어간 항목 합과 다른 정산 */
    List<Long> findAmountMismatchSettlementIds(@Param("periodStart") LocalDateTime periodStart,
                                               @Param("limit") int limit);

    /** NFR-INT-02: 정산 기준 시각이 [periodStart, periodEnd)인 구매 확정 주문 상품 중 판매 정산 항목이 없는 것 */
    List<Long> findItemMissingOrderItemIds(@Param("periodStart") LocalDateTime periodStart,
                                           @Param("periodEnd") LocalDateTime periodEnd,
                                           @Param("limit") int limit);

    /** NFR-INT-03: 확정 정산의 지급이 없거나 금액·지급일이 다름, 또는 확정 전 정산에 지급이 있음 */
    List<Long> findPayoutMismatchSettlementIds(@Param("periodStart") LocalDateTime periodStart,
                                               @Param("limit") int limit);
}