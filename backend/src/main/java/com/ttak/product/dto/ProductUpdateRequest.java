package com.ttak.product.dto;

import com.ttak.product.domain.Product;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 상품 수정 요청 (FR-PRD-02). 규칙은 등록(ProductCreateRequest)과 같고, 이미지만 없다 (이미지 변경은 P2, FR-PRD-06).
 *
 * PUT이라 모든 값을 보낸다. 일부만 보내는 수정(PATCH)이 아니라서, 빠진 값은 "안 바꿈"이 아니라 400이다.
 * 화면은 상세를 불러와 모든 칸을 채운 상태로 보낸다.
 */
public record ProductUpdateRequest(

        @NotBlank(message = "필수 값입니다")
        @Size(max = Product.MAX_NAME_LENGTH, message = "100자 이하여야 합니다")
        String name,

        @NotNull(message = "필수 값입니다")
        @Positive(message = "올바른 카테고리가 아닙니다")
        Long categoryId,

        @NotNull(message = "필수 값입니다")
        @Min(value = Product.MIN_PRICE, message = "100원 이상이어야 합니다")
        @Max(value = Product.MAX_PRICE, message = "1억 원 이하여야 합니다")
        Long price,

        @NotNull(message = "필수 값입니다")
        @Min(value = Product.MIN_SHIPPING_FEE, message = "0원 이상이어야 합니다")
        @Max(value = Product.MAX_SHIPPING_FEE, message = "10만 원 이하여야 합니다")
        Long shippingFee
) {
    public ProductUpdateRequest {
        name = name == null ? null : name.strip();
    }
}