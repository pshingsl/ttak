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

    /**
     * 업로드한 이미지를 상품의 대표 이미지로 연결한다 (E-04, ERD product_image "업로드와 연결").
     * 내가 올렸고 아직 어떤 상품에도 붙지 않은 이미지만. 붙이는 상품이 내 상품인지는 복합 외래 키가 막는다 (V5).
     *
     * @return 바뀐 행 수. 0이면 없거나, 남의 이미지거나, 이미 쓴 이미지
     */
    int linkAsMain(@Param("imageId") long imageId, @Param("productId") long productId, @Param("sellerId") long sellerId);
}