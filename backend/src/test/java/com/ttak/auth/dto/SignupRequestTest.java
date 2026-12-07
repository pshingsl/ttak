package com.ttak.auth.dto;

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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 회원가입 입력 규칙 (api.md 4.1-1).
 * Spring 없이 Bean Validation 검사기만 만들어서 확인한다. 컨트롤러 테스트보다 훨씬 빨라서 경계값을 많이 넣어 볼 수 있다.
 */
class SignupRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    private static final String VALID_LOGIN_ID = "testuser01";
    private static final String VALID_PASSWORD = "Test1234!";
    private static final String VALID_NICKNAME = "테스트회원";

    /** @BeforeAll: 이 클래스의 테스트 전체에서 한 번만 실행. 검사기를 만드는 비용이 커서 한 번만 만든다. */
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
    @DisplayName("[API 4.1-1] 규칙에 맞는 요청은 오류가 없다")
    void validRequest() {
        assertThat(validate(VALID_LOGIN_ID, VALID_PASSWORD, VALID_NICKNAME)).isEmpty();
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"")
    @ValueSource(strings = {
            "abc",                       // 3자 (경계 바깥)
            "a12345678901234567890",     // 21자 (경계 바깥)
            "TestUser01",                // 대문자
            "test_01",                   // 밑줄
            "테스트아이디",                // 한글
            ""                           // 빈 값
    })
    @DisplayName("[API 4.1-1] 아이디 규칙(영문 소문자·숫자 4~20자)을 어기면 loginId 오류")
    void invalidLoginId(String loginId) {
        assertThat(fieldsOf(validate(loginId, VALID_PASSWORD, VALID_NICKNAME))).containsExactly("loginId");
    }

    @Test
    @DisplayName("[API 4.1-1] 아이디 규칙 위반 메시지는 @LoginId의 한국어 안내 문장 하나다 (@Pattern의 영어 기본 메시지가 아님)")
    void loginIdViolationUsesSingleKoreanMessage() {
        Set<ConstraintViolation<SignupRequest>> violations = validate("AB", VALID_PASSWORD, VALID_NICKNAME);

        assertThat(violations)
                .singleElement()
                .extracting(ConstraintViolation::getMessage)
                .isEqualTo("영문 소문자와 숫자로 4~20자여야 합니다");
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"")
    @ValueSource(strings = {"test", "a1234567890123456789"})   // 4자, 20자 (경계 안쪽)
    @DisplayName("[API 4.1-1] 아이디 4자와 20자는 통과한다")
    void boundaryLoginIdIsValid(String loginId) {
        assertThat(validate(loginId, VALID_PASSWORD, VALID_NICKNAME)).isEmpty();
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"")
    @ValueSource(strings = {
            "Te1!xyz",          // 7자 (경계 바깥)
            "abcdefgh",         // 영문만
            "abcd1234",         // 특수문자 없음
            "12345678!",        // 영문 없음
            "Abcdefg!",         // 숫자 없음
            "비밀번호1234!a",    // 한글 포함 (BCrypt 72바이트 문제)
            "Test 1234!",       // 공백 포함
    })
    @DisplayName("[API 4.1-1] 비밀번호 규칙(영문·숫자·특수문자 포함 8~64자, ASCII만)을 어기면 password 오류")
    void invalidPassword(String password) {
        assertThat(fieldsOf(validate(VALID_LOGIN_ID, password, VALID_NICKNAME))).containsExactly("password");
    }

    @Test
    @DisplayName("[API 4.1-1] 비밀번호 64자는 통과하고 65자는 막는다")
    void passwordLengthBoundary() {
        String password64 = "Aa1!" + "a".repeat(60);
        String password65 = "Aa1!" + "a".repeat(61);

        assertThat(validate(VALID_LOGIN_ID, password64, VALID_NICKNAME)).isEmpty();
        assertThat(fieldsOf(validate(VALID_LOGIN_ID, password65, VALID_NICKNAME))).containsExactly("password");
    }

    @Test
    @DisplayName("[API 4.1-1] 닉네임 1자와 21자는 막는다")
    void nicknameLengthBoundary() {
        assertThat(fieldsOf(validate(VALID_LOGIN_ID, VALID_PASSWORD, "가"))).containsExactly("nickname");
        assertThat(fieldsOf(validate(VALID_LOGIN_ID, VALID_PASSWORD, "가".repeat(21)))).containsExactly("nickname");
    }

    @Test
    @DisplayName("[L-5] 검증 오류 메시지에 사용자가 보낸 비밀번호가 들어가지 않는다")
    void violationMessageDoesNotContainPassword() {
        Set<ConstraintViolation<SignupRequest>> violations = validate(VALID_LOGIN_ID, "secret!!", VALID_NICKNAME);

        assertThat(violations).allSatisfy(v -> assertThat(v.getMessage()).doesNotContain("secret!!"));
    }

    @Test
    @DisplayName("[NFR-SEC-08] toString()에 비밀번호 원문이 들어가지 않는다 (요청을 로그에 찍어도 안전)")
    void toStringHidesPassword() {
        SignupRequest request = new SignupRequest(VALID_LOGIN_ID, VALID_PASSWORD, VALID_NICKNAME);

        assertThat(request.toString()).doesNotContain(VALID_PASSWORD).contains("***");
    }

    private static Set<ConstraintViolation<SignupRequest>> validate(String loginId, String password, String nickname) {
        return validator.validate(new SignupRequest(loginId, password, nickname));
    }

    /** 오류가 난 필드 이름만 꺼낸다. 예: ["loginId"] */
    private static Set<String> fieldsOf(Set<ConstraintViolation<SignupRequest>> violations) {
        return violations.stream()
                .map(v -> v.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());
    }
}