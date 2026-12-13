package com.ttak.payout.mapper;

import com.ttak.payout.domain.Payout;
import org.apache.ibatis.annotations.Mapper;

/** payout 테이블 SQL. SQL은 resources/mapper/payout/PayoutMapper.xml */
@Mapper
public interface PayoutMapper {

    /** 지급 대기 저장. 같은 정산의 지급이 이미 있으면 uk_payout_settlement 위반 */
    void insert(Payout payout);
}