package com.ttak.common.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BusinessExceptionTest {

    @Test
    @DisplayName("[8장] 던진 예외에서 에러 코드와 메시지를 꺼낼 수 있다")
    void carriesErrorCode() {
        assertThatThrownBy(() -> {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        })
                .isInstanceOf(BusinessException.class)
                .hasMessage("권한이 없습니다")
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode())
                        .isEqualTo(ErrorCode.FORBIDDEN));
    }
}
