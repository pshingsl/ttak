package com.ttak.admin.mapper;

import com.ttak.admin.domain.CategoryFeeRate;
import com.ttak.common.money.FeeRate;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** fee_rate 테이블 SQL. SQL은 resources/mapper/admin/FeeRateMapper.xml. 취소(P2)는 그때 추가 */
@Mapper
public interface FeeRateMapper {

    /**
     * 그 시각에 유효한 요율 (POL-05, ERD "주문 시점 요율 찾기").
     * **이 프로젝트에서 "적용되는 요율"을 찾는 SQL은 이것 하나뿐이다.**
     * 주문(9-3)은 주문 시각으로, 관리자 5%p 비교(9-7)는 새 요율 시작 1초 전으로 부른다.
     * 비슷한 SQL을 또 만들면, 한쪽만 status 조건을 빠뜨려 취소한 요율이 적용되는 사고가 난다 (ERD).
     *
     * @return 없으면 빈 값 (그 시각에 시작된 ACTIVE 요율이 없는 카테고리)
     */
    Optional<FeeRate> findRateAt(@Param("categoryId") long categoryId, @Param("at") LocalDateTime at);

    /** 관리자 등록 (9-7). 저장 후 feeRateId가 채워진다. 같은 시작 시각이면 uk_fee_rate_active */
    void insert(CategoryFeeRate feeRate);

    /**
     * 관리자 이력 화면 (9-7). 취소 포함 전부. "적용되는 요율"을 고르지 않고 줄을 보여주기만 한다.
     * @param categoryId null이면 전체 카테고리
     */
    List<CategoryFeeRate> findHistory(@Param("categoryId") Long categoryId);
}