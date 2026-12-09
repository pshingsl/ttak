package com.ttak.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 수수료율 등록 요청 (api.md 4.15).
 *
 * rateBps에 @Min/@Max를 붙이지 않는 이유: 범위 밖은 api.md에 FEE_RATE_INVALID(400)로 정해져 있고,
 * 상한(30%)은 설정값이라 어노테이션에 숫자로 쓸 수 없다. FeeRateRegistrationPolicy가 검사한다.
 *
 * [confirmLargeChange가 boolean이 아니라 Boolean인 이유] (9-7 트러블슈팅)
 * Jackson 3은 기본형(boolean, int) 칸이 JSON에 없으면 오류를 낸다 (FAIL_ON_NULL_FOR_PRIMITIVES가 기본으로 켜짐).
 * Jackson 2는 조용히 false로 넣어서, 예전 예제처럼 boolean으로 쓰면 "안 보냄"이 400(fields 없음)이 된다.
 * Boolean으로 받고, 안 보냈으면(null) 아래 생성자에서 false로 바꾼다 = "확인 안 함".
 *
 * [초 미만을 자르는 이유] fee_rate.valid_from은 DATETIME(초 단위)이라 MySQL이 소수 초를 반올림한다.
 * "00:00:00.7"을 보내면 "00:00:01"로 저장되어, 검사한 시각과 저장된 시각이 달라진다.
 */
public record FeeRateRegisterRequest(

        @NotNull(message = "필수 값입니다")
        @Positive(message = "올바른 카테고리가 아닙니다")
        Long categoryId,

        @NotNull(message = "필수 값입니다")
        Integer rateBps,

        @NotNull(message = "필수 값입니다")
        LocalDateTime validFrom,

        Boolean confirmLargeChange
) {

    public FeeRateRegisterRequest {
        validFrom = validFrom == null ? null : validFrom.truncatedTo(ChronoUnit.SECONDS);
        confirmLargeChange = Boolean.TRUE.equals(confirmLargeChange);   // null(안 보냄) → false
    }
}