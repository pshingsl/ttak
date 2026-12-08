package com.ttak.product.mapper;

import com.ttak.product.domain.Product;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** product 테이블 SQL. SQL은 resources/mapper/product/ProductMapper.xml */
@Mapper
public interface ProductMapper {

    /** 저장. 저장 후 productId가 채워진다 */
    void insert(Product product);

    /** 판매자의 삭제되지 않은 상품 수 (데모 판매자 상한 확인, S-10) */
    int countNotDeletedBySellerId(@Param("sellerId") long sellerId);
}