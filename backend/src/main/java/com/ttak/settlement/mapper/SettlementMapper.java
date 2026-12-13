package com.ttak.settlement.mapper;

import com.ttak.settlement.domain.Settlement;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

/** settlement 테이블 SQL. SQL은 resources/mapper/settlement/SettlementMapper.xml */
@Mapper
public interface SettlementMapper {

    /** 1차 확정 정산 저장 (PENDING). 같은 판매자·같은 기간이 있으면 uk_settlement_seller_period 위반 */
    void insert(Settlement settlement);

    /** 이 판매자의 이 기간 정산이 이미 있는가 (1차 확정을 다시 실행했을 때 건너뛰려고) */
    boolean existsBySellerAndPeriod(@Param("sellerId") long sellerId, @Param("periodStart") LocalDateTime periodStart);
}