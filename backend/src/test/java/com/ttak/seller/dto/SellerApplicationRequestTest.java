package com.ttak.seller.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.assertj.core.api.Assertions.assertThat;

/** 판매자 신청 입력 규칙 (api.md 4.3). Spring 없이 검사기만 쓴다 (SignupRequestTest와 같은 방식) */
class SellerApplicationRequestTest {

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
    @DisplayName("[API 4.3] 하이픈·공백(전각 포함)은 지우고 받는다")
    void separatorsAreRemoved() {
        SellerApplicationRequest request = request("123-45-67890", "110 234　567890");

        assertThat(request.businessNumber()).isEqualTo("1234567890");
        assertThat(request.account().accountNumber()).isEqualTo("110234567890");
        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    @DisplayName("[API 4.3] 사업자번호가 숫자 10자리가 아니면 businessNumber 오류")
    void invalidBusinessNumber() {
        assertThat(fields(validator.validate(request("12345-6789", "110234567890")))).containsExactly("businessNumber");
        assertThat(fields(validator.validate(request("12345abcde", "110234567890")))).containsExactly("businessNumber");
    }

    @Test
    @DisplayName("[API 4.3] 계좌번호 오류는 account.accountNumber로 나온다 (안쪽 객체도 검사됨)")
    void invalidAccountNumberIsNested() {
        assertThat(fields(validator.validate(request("1234567890", "12345")))).containsExactly("account.accountNumber");
    }

    @Test
    @DisplayName("[NFR-SEC-08] toString()에 계좌번호 원문이 없다")
    void toStringHidesAccountNumber() {
        assertThat(request("1234567890", "110234567890").toString()).doesNotContain("110234567890");
    }

    private static SellerApplicationRequest request(String businessNumber, String accountNumber) {
        return new SellerApplicationRequest(businessNumber, "테스트공방",
                new SellerApplicationRequest.AccountRequest("004", accountNumber, "홍길동"));
    }

    private static java.util.List<String> fields(Set<ConstraintViolation<SellerApplicationRequest>> violations) {
        return violations.stream().map(v -> v.getPropertyPath().toString()).toList();
    }
}