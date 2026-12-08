package com.ttak.product.domain;

import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 상품 이미지 (ERD product_image). 업로드 직후에는 상품에 연결되지 않은 상태다 (E-04).
 * 상품 연결(productId, sortOrder, isMain)은 상품 등록(8-3)의 조건부 UPDATE가 한다.
 */
@Getter
public class ProductImage {

    private Long productImageId;
    private Long sellerId;
    private Long productId;
    private String storageKey;
    private String contentType;
    private Integer sizeBytes;
    private Integer sortOrder;
    private Boolean isMain;
    private LocalDateTime createdAt;

    /** MyBatis 전용 */
    private ProductImage() {
    }

    /**
     * 업로드한 이미지. 상품 없음, 순서 없음, 대표 아님 (DB의 ck_product_image_link와 같은 규칙).
     *
     * @param type 파일 앞부분으로 판단한 형식 (ImageType.detect). 요청의 Content-Type이 아니다
     */
    public static ProductImage uploaded(long sellerId, String storageKey, ImageType type, int sizeBytes,
                                        LocalDateTime now) {
        if (sizeBytes <= 0) {
            throw new IllegalArgumentException("sizeBytes는 0보다 커야 합니다");
        }
        ProductImage image = new ProductImage();
        image.sellerId = sellerId;
        image.storageKey = Objects.requireNonNull(storageKey, "storageKey");
        image.contentType = Objects.requireNonNull(type, "type").contentType();
        image.sizeBytes = sizeBytes;
        image.isMain = false;
        image.createdAt = Objects.requireNonNull(now, "now");
        return image;
    }
}