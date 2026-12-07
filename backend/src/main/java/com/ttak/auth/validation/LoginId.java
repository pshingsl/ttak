package com.ttak.auth.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Pattern;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 아이디 규칙: 영문 소문자와 숫자로 4~20자 (api.md 4.1-1).
 *
 * [왜 직접 만든 어노테이션인가]
 * 아이디를 받는 곳(회원가입, 중복 확인, 앞으로 생길 곳)마다 정규식과 안내 문장을 따로 쓰면,
 * 하나만 바꾸고 다른 곳을 빠뜨리기 쉽다. 규칙에 이름(@LoginId)을 붙여서, 쓰는 곳은 이 이름만 쓰게 한다.
 * 규칙이 바뀌면 이 파일만 고친다.
 *
 * [어떻게 동작하나: "조합 어노테이션"]
 * 이 어노테이션 위에 붙은 @Pattern이 실제 검사를 한다. 즉 @LoginId = @Pattern(...)에 이름을 붙인 것이다.
 *   @Constraint(validatedBy = {})  "이건 검증 어노테이션이다. 직접 검사하는 클래스는 없고, 위에 붙은 것들로 검사한다"
 *   @ReportAsSingleViolation       위에 붙은 검사가 실패하면, 그 검사의 메시지 대신 아래 message() 하나만 보고한다
 *                                  (이게 없으면 @Pattern의 기본 영어 메시지가 나온다)
 *
 * [null은 통과시킨다]
 * @Pattern은 null을 "검사할 게 없음"으로 보고 통과시킨다. 필수 여부는 쓰는 곳에서 @NotNull로 따로 정한다.
 * (경로 변수처럼 null이 올 수 없는 곳도 있어서, 필수 여부까지 묶지 않았다)
 *
 * [앞으로 정규식으로 안 되는 규칙이 생기면]
 * 예: admin, root 같은 예약어 금지. 그때는 검사 클래스(ConstraintValidator)를 만들어
 * @Constraint(validatedBy = LoginIdValidator.class)로 연결하면 된다. 쓰는 곳은 그대로 @LoginId다.
 */
@Documented
@Constraint(validatedBy = {})
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Pattern(regexp = "^[a-z0-9]{4,20}$")
@ReportAsSingleViolation
public @interface LoginId {

    // 아래 세 가지는 Bean Validation 규칙상 모든 검증 어노테이션에 반드시 있어야 한다.

    /** 규칙을 어겼을 때 응답 fields의 reason에 나가는 문장. 사용자가 보낸 값은 넣지 않는다 (L-5). */
    String message() default "영문 소문자와 숫자로 4~20자여야 합니다";

    /** 상황별로 검사를 나눌 때 쓰는 기능(그룹). 지금은 쓰지 않는다. */
    Class<?>[] groups() default {};

    /** 검사 실패에 추가 정보를 붙일 때 쓰는 기능. 지금은 쓰지 않는다. */
    Class<? extends Payload>[] payload() default {};
}