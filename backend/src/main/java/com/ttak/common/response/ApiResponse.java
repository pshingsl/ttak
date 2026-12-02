package com.ttak.common.response;

import com.ttak.common.exception.ErrorCode;

import java.util.List;

/**
 * 모든 API의 응답 형식 (api.md 1.3).
 * 성공: { "success": true,  "data": {...}, "error": null }
 * 실패: { "success": false, "data": null,  "error": {...} }
 */
public record ApiResponse<T>(boolean success, T data, ErrorResponse error) {

    public ApiResponse {
        if (success == (error != null)) {
            throw new IllegalArgumentException("성공 응답에는 error가 없어야 하고, 실패 응답에는 error가 있어야 합니다");
        }

        if (!success && data != null) {
            throw new IllegalArgumentException("실패 응답에는 data가 없어야 합니다");
        }
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null);
    }

    public static ApiResponse<Void> ok() {
        return new ApiResponse<>(true, null, null);
    }

    public static ApiResponse<Void> fail(ErrorCode errorCode) {
        return new ApiResponse<>(false, null, ErrorResponse.of(errorCode));
    }

    /**
     * 입력값 검증 실패 응답. fields는 이 응답에만 붙는다 (api.md 1.3).
     * 에러 코드를 받지 않아서 다른 에러에 fields를 붙일 수 없다.
     */
    public static ApiResponse<Void> invalidInput(List<FieldErrorResponse> fields) {
        return new ApiResponse<>(false, null, ErrorResponse.of(ErrorCode.INVALID_INPUT, fields));
    }
}