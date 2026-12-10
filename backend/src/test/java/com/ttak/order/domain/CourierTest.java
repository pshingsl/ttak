package com.ttak.order.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class CourierTest {

    @Test
    @DisplayName("[10-2] 요청 검사용 정규식은 Enum의 택배사 목록과 같다 (택배사를 추가하고 정규식을 빠뜨리면 실패)")
    void regexMatchesEnum() {
        String fromEnum = Arrays.stream(Courier.values()).map(Enum::name).collect(Collectors.joining("|"));

        assertThat(Courier.CODE_REGEX).isEqualTo(fromEnum);
    }
}