package com.ttak.product.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** 상품 등록 입력 규칙 (api.md 4.5, S-08). 경계값은 DB CHECK(V5)와 같아야 한다 */
class ProductCreateRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    @DisplayName("[S-08] 가격 100원·1억 원, 배송비 0원·10만 원은 통과한다 (경계 안쪽)")
    void boundariesPass() {
        assertThat(validate("지갑", 100L, 0L)).isEmpty();
        assertThat(validate("지갑", 100_000_000L, 100_000L)).isEmpty();
    }

    @Test
    @DisplayName("[S-08] 가격 99원, 1억 1원은 price 오류")
    void priceOutOfRange() {
        assertThat(fields(validate("지갑", 99L, 0L))).containsExactly("price");
        assertThat(fields(validate("지갑", 100_000_001L, 0L))).containsExactly("price");
    }

    @Test
    @DisplayName("[S-08] 배송비 -1원, 10만 1원은 shippingFee 오류")
    void shippingFeeOutOfRange() {
        assertThat(fields(validate("지갑", 10_000L, -1L))).containsExactly("shippingFee");
        assertThat(fields(validate("지갑", 10_000L, 100_001L))).containsExactly("shippingFee");
    }

    @Test
    @DisplayName("[API 4.5] 상품명은 앞뒤 공백을 지우고, 공백만 있거나 100자를 넘으면 name 오류")
    void name() {
        assertThat(new ProductCreateRequest("  지갑  ", 1L, 100L, 0L, 1L).name()).isEqualTo("지갑");
        assertThat(fields(validate("   ", 10_000L, 0L))).containsExactly("name");
        assertThat(fields(validate("가".repeat(101), 10_000L, 0L))).containsExactly("name");
    }

    @Test
    @DisplayName("[API 4.5] 배송비를 안 보내면(null) 0원이 아니라 오류다 (무료 배송과 구분)")
    void missingShippingFeeIsNotZero() {
        assertThat(fields(validate("지갑", 10_000L, null))).containsExactly("shippingFee");
    }

    private static Set<ConstraintViolation<ProductCreateRequest>> validate(String name, Long price, Long shippingFee) {
        return validator.validate(new ProductCreateRequest(name, 1L, price, shippingFee, 1L));
    }

    private static List<String> fields(Set<ConstraintViolation<ProductCreateRequest>> violations) {
        return violations.stream().map(v -> v.getPropertyPath().toString()).toList();
    }
}