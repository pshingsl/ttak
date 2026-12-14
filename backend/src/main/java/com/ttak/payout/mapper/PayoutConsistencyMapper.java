package com.ttak.payout.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 지급 정합성 점검 쿼리 (NFR-INT-03). SQL은 resources/mapper/payout/PayoutConsistencyMapper.xml.
 * 하루([dayStart, dayEnd))에 지급 완료·성공한 것만 본다 (11-4 결정의 "이번 실행 범위"를 지급에 맞춘 것).
 * 정산 상태를 함께 봐야 해서 settlement 테이블도 읽는다 (읽기만, 11-4 점검 쿼리와 같은 이유)
 */
@Mapper
public interface PayoutConsistencyMapper {

    List<Long> findPaidWithoutOneSuccess(@Param("dayStart") LocalDateTime dayStart,
                                         @Param("dayEnd") LocalDateTime dayEnd, @Param("limit") int limit);

    List<Long> findSuccessNotPaid(@Param("dayStart") LocalDateTime dayStart,
                                  @Param("dayEnd") LocalDateTime dayEnd, @Param("limit") int limit);

    List<Long> findSettlementNotPaid(@Param("dayStart") LocalDateTime dayStart,
                                     @Param("dayEnd") LocalDateTime dayEnd, @Param("limit") int limit);
}