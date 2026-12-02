package com.ttak.common.response;

/**
 * 어떤 입력값이 왜 틀렸는지. 사용자가 보낸 값은 담지 않는다 (api.md 5장, conventions.md 10장).
 */
public record FieldErrorResponse(String field, String reason) {
}
