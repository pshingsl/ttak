package com.ttak.settlement.mapper;

import com.ttak.settlement.domain.Settlement;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** settlement 테이블 SQL. SQL은 resources/mapper/settlement/SettlementMapper.xml */
@Mapper
public interface SettlementMapper {

    /** 1차 확정 정산 저장 (PENDING). 같은 판매자·같은 기간이 있으면 uk_settlement_seller_period 위반 */
    void insert(Settlement settlement);

    /** 이 판매자의 이 기간 정산이 이미 있는가 (1차 확정을 다시 실행했을 때 건너뛰려고) */
    boolean existsBySellerAndPeriod(@Param("sellerId") long sellerId, @Param("periodStart") LocalDateTime periodStart);


    /**
     * 2차 확정 대상 판매자: 이 기간의 PENDING 정산을 가진 판매자를 afterSellerId 다음부터 순서대로 limit명.
     * 처리하면 PENDING에서 빠지므로 마지막 판매자 다음부터 읽는다 (conventions.md 17장)
     */
    List<Long> findPendingSellerIds(@Param("periodStart") LocalDateTime periodStart,
                                    @Param("afterSellerId") long afterSellerId, @Param("limit") int limit);

    /** 판매자의 이 기간 정산을 읽으면서 잠근다 (2차 확정을 두 실행이 동시에 해도 한쪽만) */
    Optional<Settlement> findBySellerAndPeriodForUpdate(@Param("sellerId") long sellerId,
                                                        @Param("periodStart") LocalDateTime periodStart);

    /** T-41. PENDING인 행만 바뀐다. @return 바뀐 행 수 */
    int secondConfirm(Settlement settlement);
}