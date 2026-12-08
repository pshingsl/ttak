package com.ttak.product.domain;

import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 상품 (ERD product). 금액은 Money로 다룬다 (conventions.md 3장). DB 변환은 MoneyTypeHandler가 한다.
 *
 * [범위 상수를 public으로 둔 이유]
 * 요청 DTO의 @Min, @Max도 이 상수를 쓴다. 규칙이 DTO·도메인·DB(ck_product_price) 세 곳에 있는데,
 * 앞의 두 곳은 이 상수 하나를 보게 해서 갈라지지 않게 한다. (DB는 V5에 숫자로 적혀 있다)
 */
@Getter
public class Product {

    public static final long MIN_PRICE = 100L;                 // 수수료가 0원이 되는 1원짜리 상품을 막음 (S-08)
    public static final long MAX_PRICE = 100_000_000L;         // 1억 원
    public static final long MIN_SHIPPING_FEE = 0L;            // 무료 배송 허용
    public static final long MAX_SHIPPING_FEE = 100_000L;      // 10만 원
    public static final int MAX_NAME_LENGTH = 100;             // DB VARCHAR(100)

    private Long productId;
    private Long sellerId;
    private Long categoryId;
    private String name;
    private Money price;
    private Money shippingFee;
    private ProductStatus status;
    private LocalDateTime deletedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private Product() {
    }

    /** 상품 등록 (FR-PRD-01). 처음 상태는 판매 중 */
    public static Product register(long sellerId, long categoryId, String name, Money price, Money shippingFee,
                                   LocalDateTime now) {
        Product product = new Product();
        product.sellerId = sellerId;
        product.categoryId = categoryId;
        product.name = requireName(name);
        product.price = requireRange(price, MIN_PRICE, MAX_PRICE, "price");
        product.shippingFee = requireRange(shippingFee, MIN_SHIPPING_FEE, MAX_SHIPPING_FEE, "shippingFee");
        product.status = ProductStatus.ON_SALE;
        product.createdAt = Objects.requireNonNull(now, "now");
        product.updatedAt = now;
        return product;
    }

    private static String requireName(String name) {
        if (name == null || name.isBlank() || name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("name은 1~" + MAX_NAME_LENGTH + "자여야 합니다");
        }
        return name;
    }

    /** 요청 DTO에서 먼저 막으므로, 여기 오면 우리 코드의 실수다 → IllegalArgumentException(500) */
    private static Money requireRange(Money value, long min, long max, String fieldName) {
        Objects.requireNonNull(value, fieldName);
        if (value.value() < min || value.value() > max) {
            throw new IllegalArgumentException(fieldName + "는 " + min + "~" + max + " 사이여야 합니다");
        }
        return value;
    }
}