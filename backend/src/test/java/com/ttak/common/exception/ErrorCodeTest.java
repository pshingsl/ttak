package com.ttak.common.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import static org.assertj.core.api.Assertions.assertThat;

class ErrorCodeTest {

    @ParameterizedTest(name = "{0}")
    @EnumSource(ErrorCode.class)
    @DisplayName("[API 5장] 모든 에러 코드는 명세에 있는 상태와 비어 있지 않은 메시지를 가진다")
    void everyCodeHasErrorStatusAndMessage(ErrorCode errorCode) {
        assertThat(errorCode.getStatus()).isIn(400, 401, 403, 404, 405, 409, 429, 500, 502);
        assertThat(errorCode.getMessage()).isNotBlank();
    }
}