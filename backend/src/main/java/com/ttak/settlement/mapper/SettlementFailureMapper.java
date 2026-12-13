package com.ttak.settlement.mapper;

import com.ttak.settlement.domain.SettlementFailure;
import org.apache.ibatis.annotations.Mapper;

/** settlement_failure 테이블 SQL. 조회(FR-STL-12)는 P2 */
@Mapper
public interface SettlementFailureMapper {

    void insert(SettlementFailure failure);
}