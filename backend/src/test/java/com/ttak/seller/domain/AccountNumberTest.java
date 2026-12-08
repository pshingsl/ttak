package com.ttak.seller.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountNumberTest {

    @Test
    @DisplayName("[POL-37] 가린 값은 앞 3자리와 뒤 3자리만 보여준다")
    void masked() {
        assertThat(new AccountNumber("0000000000123").masked()).isEqualTo("000-***-***123");
        assertThat(new AccountNumber("1234567890").masked()).isEqualTo("123-***-***890");
    }

    @Test
    @DisplayName("[conventions 10장] toString()에는 원문이 없고 가린 값만 있다 (로그에 찍혀도 안전)")
    void toStringIsMasked() {
        AccountNumber accountNumber = new AccountNumber("1102345678789");

        assertThat(accountNumber.toString())
                .doesNotContain("1102345678789")
                .contains("110-***-***789");
    }

    /**
     * @ParameterizedTest + @ValueSource: 같은 테스트를 값만 바꿔 여러 번 돌린다.
     * 아래 값마다 한 번씩, 모두 거부되어야 한다.
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "123456789",            // 9자리 (너무 짧음)
            "12345678901234567",    // 17자리 (너무 김)
            "110-234-567890",       // 하이픈 (정리는 요청 DTO에서 한다)
            "11023456789a"          // 숫자가 아님
    })
    @DisplayName("[POL-37] 숫자 10~16자리가 아니면 거부하고, 메시지에 값을 넣지 않는다")
    void rejectsInvalidFormat(String value) {
        assertThatThrownBy(() -> new AccountNumber(value))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining(value);
    }
}