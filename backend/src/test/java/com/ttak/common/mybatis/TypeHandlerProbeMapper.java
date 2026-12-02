package com.ttak.common.mybatis;

import com.ttak.common.money.FeeRate;
import com.ttak.common.money.Money;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * TypeHandler 등록 확인용. 테스트 코드에만 있다.
 */
@Mapper
interface TypeHandlerProbeMapper {

    @Select("SELECT #{amount}")
    Money echoMoney(Money amount);

    @Select("SELECT NULL")
    Money nullMoney();

    @Select("SELECT #{rate}")
    FeeRate echoFeeRate(FeeRate rate);
}