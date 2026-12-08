package com.ttak.product.mapper;

import com.ttak.product.domain.ProductImage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.Optional;

/** product_image 테이블 SQL. SQL은 resources/mapper/product/ProductImageMapper.xml */
@Mapper
public interface ProductImageMapper {

    /** 업로드한 이미지 저장. 저장 후 productImageId가 채워진다 */
    void insert(ProductImage image);

    /** 저장 경로로 형식을 찾는다. 이미지를 내려줄 때 Content-Type을 정하려고 (S-03 5번) */
    Optional<String> findContentTypeByStorageKey(@Param("storageKey") String storageKey);
}