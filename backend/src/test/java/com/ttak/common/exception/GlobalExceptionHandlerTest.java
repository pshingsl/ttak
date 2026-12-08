package com.ttak.common.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

class GlobalExceptionHandlerTest {

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new TestController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .defaultResponseCharacterEncoding(StandardCharsets.UTF_8)
            .build();

    @RestController
    @RequestMapping("/test")
    static class TestController {

        @GetMapping("/business")
        public void business() {
            throw new BusinessException(ErrorCode.FORBIDDEN, "sellerId=42");
        }

        @PostMapping("/body")
        public void body(@Valid @RequestBody TestRequest request) {
        }

        @GetMapping("/items/{id}")
        public void item(@PathVariable long id) {
        }

        @GetMapping("/search")
        public void search(@RequestParam @Size(max = 50) String keyword) {
        }

        @GetMapping("/boom")
        public void boom() {
            throw new IllegalStateException("계좌번호 0000000000123 처리 실패");
        }

        /**
         * 매핑하지 않은 제약의 예시. 현재 계좌가 두 개가 되는 건 사용자 잘못이 아니라 우리 코드의 버그라서
         * 앞으로도 409로 매핑하지 않고 500이어야 한다. (7-3 전에는 uk_seller_active_business_number를 썼는데, 7-3에서 매핑해서 바꿈)
         */
        @GetMapping("/duplicate")
        public void duplicate() {
            throw new DuplicateKeyException(
                    "Duplicate entry '10-1' for key 'seller_account.uk_seller_account_active'");
        }

        @GetMapping("/duplicate-business-number")
        public void duplicateBusinessNumber() {
            throw new DuplicateKeyException(
                    "Duplicate entry '0000000000' for key 'seller.uk_seller_active_business_number'");
        }

        @GetMapping("/duplicate-login-id")
        public void duplicateLoginId() {
            throw new DuplicateKeyException(
                    "Duplicate entry 'testuser01' for key 'member.uk_member_login_id'");
        }
    }

    public record TestRequest(@Min(100) long price) {
    }

    @Test
    @DisplayName("[8장] 비즈니스 예외는 에러 코드의 상태와 메시지로 응답하고 detail은 내보내지 않는다")
    void businessExceptionHidesDetail() throws Exception {
        mockMvc.perform(get("/test/business"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.error.message").value("권한이 없습니다"))
                .andExpect(content().string(not(containsString("sellerId"))));
    }

    @Test
    @DisplayName("[API 1.3] 입력값 검증 실패는 400과 fields를 돌려주고, 보낸 값은 담지 않는다 (L-5)")
    void validationFailureHasFieldsWithoutValue() throws Exception {
        mockMvc.perform(post("/test/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"price\": 77}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fields[0].field").value("price"))
                .andExpect(content().string(not(containsString("77"))));
    }

    @Test
    @DisplayName("[API 1.3] JSON 타입이 틀리면 400이고, 보낸 값은 담지 않는다 (L-5)")
    void unreadableBodyHidesValue() throws Exception {
        mockMvc.perform(post("/test/body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"price\": \"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(content().string(not(containsString("abc"))));
    }

    @Test
    @DisplayName("[API 1.3] 경로의 숫자 자리에 글자가 오면 400이고, 그 값은 담지 않는다")
    void typeMismatchIsInvalidInput() throws Exception {
        mockMvc.perform(get("/test/items/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("id"))
                .andExpect(content().string(not(containsString("abc"))));
    }

    @Test
    @DisplayName("[A-03] 요청 파라미터 검증(@Size)에 실패하면 400과 파라미터 이름을 돌려준다")
    void parameterValidationIsInvalidInput() throws Exception {
        mockMvc.perform(get("/test/search").param("keyword", "가".repeat(51)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fields[0].field").value("keyword"));
    }

    @Test
    @DisplayName("[API 1.4] 예상하지 못한 예외는 500이고, 원인 메시지는 응답에 넣지 않는다")
    void unexpectedExceptionHidesCause() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("0000000000123"))));
    }

    @Test
    @DisplayName("[L-2] 매핑하지 않은 DB 제약 위반은 500이고, 중복된 값은 응답에 넣지 않는다")
    void unmappedConstraintIsInternalError() throws Exception {
        mockMvc.perform(get("/test/duplicate"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("10-1"))));
    }

    @Test
    @DisplayName("[E-02] 사업자번호 제약(uk_seller_active_business_number)은 409 BUSINESS_NUMBER_DUPLICATED이고, 번호는 응답에 없다")
    void businessNumberConstraintIsConflict() throws Exception {
        mockMvc.perform(get("/test/duplicate-business-number"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_NUMBER_DUPLICATED"))
                .andExpect(content().string(not(containsString("0000000000"))));
    }

    @Test
    @DisplayName("[API 1.4] 지원하지 않는 메서드로 부르면 500이 아니라 405이고, 허용하는 메서드를 알려준다")
    void unsupportedMethodIs405() throws Exception {
        mockMvc.perform(post("/test/business"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("constraintMessages")
    @DisplayName("[18장] MySQL 오류 메시지에서 제약 이름만 꺼낸다")
    void extractsConstraintName(String description, String message, String expected) {
        assertThat(GlobalExceptionHandler.constraintName(message)).isEqualTo(expected);
    }

    static Stream<Arguments> constraintMessages() {
        return Stream.of(
                Arguments.of("유니크 (테이블 이름 포함)",
                        "Duplicate entry '0000000000' for key 'seller.uk_seller_active_business_number'",
                        "uk_seller_active_business_number"),
                Arguments.of("유니크 (테이블 이름 없음)",
                        "Duplicate entry 'testuser01' for key 'uk_member_login_id'",
                        "uk_member_login_id"),
                Arguments.of("CHECK",
                        "Check constraint 'ck_payout_amount' is violated.",
                        "ck_payout_amount"),
                Arguments.of("외래 키",
                        "Cannot add or update a child row: a foreign key constraint fails "
                                + "(`ttak`.`product`, CONSTRAINT `fk_product_seller` FOREIGN KEY (`seller_id`) "
                                + "REFERENCES `seller` (`seller_id`))",
                        "fk_product_seller"),
                Arguments.of("알 수 없는 메시지", "Connection refused", null),
                Arguments.of("메시지 없음", null, null)
        );
    }

    @Test
    @DisplayName("[18장] 매핑한 DB 제약(uk_member_login_id)은 정해진 코드(409 LOGIN_ID_DUPLICATED)로 바뀌고, 중복된 값은 응답에 없다")
    void mappedConstraintUsesErrorCode() throws Exception {
        mockMvc.perform(get("/test/duplicate-login-id"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("LOGIN_ID_DUPLICATED"))
                .andExpect(content().string(not(containsString("testuser01"))));
    }
}