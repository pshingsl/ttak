package com.ttak.product.dto;

import com.ttak.product.domain.Product;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 상품 등록 요청 (api.md 4.5, FR-PRD-01, S-08).
 *
 * [금액이 Money가 아니라 Long인 이유] (conventions.md 3장)
 * 요청·응답 DTO의 금액은 숫자로 둔다. Money로 받으면 JSON이 {"value": 30000}이어야 해서 api.md와 달라진다.
 * 도메인으로 넘길 때 서비스에서 Money로 바꾼다.
 *
 * [long이 아니라 Long인 이유]
 * long(기본형)은 JSON에 값이 없으면 0이 들어가서, "안 보냄"과 "0원"을 구분할 수 없다.
 * Long이면 안 보냈을 때 null이라 @NotNull이 막는다. 배송비 0원(무료 배송)은 정상 값이라 특히 중요하다.
 *
 * [범위는 Product 상수를 쓴다] DTO와 도메인의 규칙이 갈라지지 않게.
 */
public record ProductCreateRequest(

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
        Long shippingFee,

        @NotNull(message = "필수 값입니다")
        @Positive(message = "올바른 이미지가 아닙니다")
        Long mainImageId
) {
    /** 상품명 앞뒤 공백은 지운다 (닉네임과 같은 규칙). 공백만 있으면 지운 뒤 빈 값이라 @NotBlank가 막는다 */
    public ProductCreateRequest {
        name = name == null ? null : name.strip();
    }
}