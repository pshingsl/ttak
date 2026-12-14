package com.ttak.mockbank.transfer.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 계좌번호 끝자리 규칙 (POL-19) */
class TransferOutcomeTest {

    @Test
    @DisplayName("[POL-19] 999 실패, 888 응답 없음, 777 점검 중, 그 외 성공. 하이픈이 섞여도 같다")
    void rule() {
        assertThat(TransferOutcome.of("110123456999")).isEqualTo(TransferOutcome.FAIL);
        assertThat(TransferOutcome.of("110-123-456888")).isEqualTo(TransferOutcome.SUCCEED_WITHOUT_RESPONSE);
        assertThat(TransferOutcome.of("110123456777")).isEqualTo(TransferOutcome.MAINTENANCE);
        assertThat(TransferOutcome.of("110123456123")).isEqualTo(TransferOutcome.SUCCEED);
        assertThat(TransferOutcome.of("9990")).isEqualTo(TransferOutcome.SUCCEED);   // 끝 세 자리만 본다
    }

    @Test
    @DisplayName("계좌번호는 끝 세 자리만 남겨 저장한다")
    void mask() {
        assertThat(Transfer.mask("110-123-456999")).isEqualTo("****999");
        assertThat(Transfer.mask("12")).isEqualTo("****12");
    }
}