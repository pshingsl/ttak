package com.ttak.product.mapper;

import com.ttak.product.dto.CategoryResponse;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

/** category 테이블 SQL. 카테고리 목록(8-5)도 여기에 추가한다 */
@Mapper
public interface CategoryMapper {

    boolean existsById(@Param("categoryId") long categoryId);

    /** 카테고리 전체 (GET /api/categories). 3개라 페이징하지 않는다 */
    List<CategoryResponse> findAll();
}