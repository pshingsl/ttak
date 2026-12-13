package com.ttak.payout.mapper;

import com.ttak.payout.domain.Payout;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

/** payout 테이블 SQL. SQL은 resources/mapper/payout/PayoutMapper.xml */
@Mapper
public interface PayoutMapper {

    /** 지급 대기 저장. 같은 정산의 지급이 이미 있으면 uk_payout_settlement 위반 */
    void insert(Payout payout);

    /** 판매자의 지급 대기(READY) 지급 중 가장 이른 지급일. 없으면 null */
    LocalDate findEarliestReadyPayoutDate(@Param("sellerId") long sellerId);
}