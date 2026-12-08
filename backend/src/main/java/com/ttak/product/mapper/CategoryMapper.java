package com.ttak.product.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** category 테이블 SQL. 카테고리 목록(8-5)도 여기에 추가한다 */
@Mapper
public interface CategoryMapper {

    boolean existsById(@Param("categoryId") long categoryId);
}