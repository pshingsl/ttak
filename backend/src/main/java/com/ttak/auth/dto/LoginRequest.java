package com.ttak.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(

        @NotBlank(message = "필수 값입니다")
        @Size(max = 100, message = "너무 깁니다")
        String loginId,

        @NotBlank(message = "필수 값입니다")
        @Size(max = 100, message = "너무 깁니다")
        String password
) {

    /** 비밀번호 원문이 로그에 찍히지 않게 (SignupRequest와 같은 이유, NFR-SEC-08). */
    @Override
    public String toString() {
        return "LoginRequest[loginId=" + loginId + ", password=***]";
    }
}
