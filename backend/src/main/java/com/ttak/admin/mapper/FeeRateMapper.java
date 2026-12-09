package com.ttak.admin.mapper;

import com.ttak.common.money.FeeRate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * fee_rate 테이블 SQL. SQL은 resources/mapper/admin/FeeRateMapper.xml
 * 등록(insert), 목록, 취소는 9-7·P2에서 추가한다.
 */
@Mapper
public interface FeeRateMapper {

    /**
     * 그 시각에 유효한 요율 (POL-05, ERD "주문 시점 요율 찾기").
     * **이 프로젝트에서 요율을 찾는 SQL은 이것 하나뿐이다.** 주문(9-3)과 관리자 5%p 비교(9-7)가 같이 쓴다.
     * 비슷한 SQL을 또 만들면, 한쪽만 status 조건을 빠뜨려 취소한 요율이 적용되는 사고가 난다 (ERD).
     *
     * @return 없으면 빈 값 (그 시각에 시작된 ACTIVE 요율이 없는 카테고리)
     */
    Optional<FeeRate> findRateAt(@Param("categoryId") long categoryId, @Param("at") LocalDateTime at);
}