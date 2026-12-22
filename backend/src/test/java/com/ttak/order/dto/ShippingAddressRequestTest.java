package com.ttak.order.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 배송지 입력 규칙 (api.md 4.7, 2026-12-23 결정). Spring 없이 검사기만 쓴다 (SellerApplicationRequestTest와 같은 방식).
 * 화면 규칙(frontend shippingForm.ts)과 같은 예시를 쓴다. 한쪽을 바꾸면 다른 쪽도 바꾼다.
 * 값은 모두 가짜 (conventions.md 16장).
 */
class ShippingAddressRequestTest {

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
    @DisplayName("[API 4.7] 맞는 값이면 오류 없음. 전화번호 하이픈·공백은 지우고 받는다")
    void validAddress() {
        ShippingAddressRequest request = request("홍길동", "010-0000-0000", "01234");

        assertThat(validator.validate(request)).isEmpty();
        assertThat(request.phone()).isEqualTo("01000000000");
    }

    @ParameterizedTest
    @ValueSource(strings = {"홍길동", "John Smith", "남궁 민수", "Li"})
    @DisplayName("[API 4.7] 받는 분: 한글·영문·공백 2~50자는 통과")
    void receiverAccepted(String receiver) {
        assertThat(fields(request(receiver, "01000000000", "01234"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"홍길동2", "1234", "홍길동(회사)", "hong@test", "ㅎㄱㄷ", "홍", "  "})
    @DisplayName("[API 4.7] 받는 분: 숫자·특수문자·자음모음만·1자·공백만은 receiver 오류 하나")
    void receiverRejected(String receiver) {
        assertThat(fields(request(receiver, "01000000000", "01234"))).containsExactly("receiver");
    }

    @Test
    @DisplayName("[API 4.7] 받는 분: 51자는 receiver 오류 (DB 컬럼 50자)")
    void receiverTooLong() {
        assertThat(fields(request("가".repeat(51), "01000000000", "01234"))).containsExactly("receiver");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "010-0000-0000",   // 휴대폰 010은 11자리
            "011-000-0000",    // 옛 휴대폰 10자리
            "019-0000-0000",   // 옛 휴대폰 11자리
            "02-000-0000",     // 서울 9자리
            "02-0000-0000",    // 서울 10자리
            "031-000-0000",    // 지역번호 10자리
            "064-0000-0000",   // 지역번호 11자리
            "070-0000-0000"    // 인터넷전화 11자리
    })
    @DisplayName("[API 4.7] 연락처: 국내 휴대폰·지역번호·070 형식은 통과")
    void phoneAccepted(String phone) {
        assertThat(fields(request("홍길동", phone, "01234"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "010-000-0000",    // 010인데 10자리
            "02-00-0000",      // 서울인데 8자리
            "030-000-0000",    // 없는 지역번호
            "080-000-0000",    // 수신자 부담(배송 연락처로 안 씀)
            "12345678901",     // 0으로 시작하지 않음
            "010-abcd-0000",   // 글자
            "010-0000-00000"   // 12자리
    })
    @DisplayName("[API 4.7] 연락처: 형식이 다르면 phone 오류")
    void phoneRejected(String phone) {
        assertThat(fields(request("홍길동", phone, "01234"))).containsExactly("phone");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1234", "123456", "70000", "abcde"})
    @DisplayName("[API 4.7] 우편번호: 5자리가 아니거나 첫 자리가 0~6이 아니면 zipCode 오류")
    void zipCodeRejected(String zipCode) {
        assertThat(fields(request("홍길동", "01000000000", zipCode))).containsExactly("zipCode");
    }

    @Test
    @DisplayName("[NFR-SEC-08] toString()에 이름·전화번호가 없다")
    void toStringHidesPersonalInfo() {
        assertThat(request("홍길동", "01000000000", "01234").toString())
                .doesNotContain("홍길동")
                .doesNotContain("01000000000");
    }

    private static ShippingAddressRequest request(String receiver, String phone, String zipCode) {
        return new ShippingAddressRequest(receiver, phone, zipCode, "서울시 테스트구 가짜로 1", null);
    }

    private static Set<String> fields(ShippingAddressRequest request) {
        Set<ConstraintViolation<ShippingAddressRequest>> violations = validator.validate(request);
        return violations.stream().map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }
}
