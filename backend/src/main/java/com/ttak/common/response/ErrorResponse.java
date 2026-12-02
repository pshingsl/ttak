package com.ttak.common.response;

import com.ttak.common.exception.ErrorCode;
import java.util.List;

/**
 * 실패 응답의 error 부분. fields는 입력값 검증 실패일 때만 채운다 (api.md 1.3).
 */
public record ErrorResponse(String code, String message, List<FieldErrorResponse> fields) {

    static ErrorResponse of(ErrorCode errorCode) {
        return new ErrorResponse(errorCode.name(), errorCode.getMessage(), null);
    }

    static ErrorResponse of(ErrorCode errorCode, List<FieldErrorResponse> fields) {
        return new ErrorResponse(errorCode.name(), errorCode.getMessage(), List.copyOf(fields));
    }
}
