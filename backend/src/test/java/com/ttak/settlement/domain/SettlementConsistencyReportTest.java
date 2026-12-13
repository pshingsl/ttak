package com.ttak.settlement.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 정합성 점검 결과 (NFR-INT-02 ~ 04) */
class SettlementConsistencyReportTest {

    @Test
    @DisplayName("[11-4] 셋 다 비어 있어야 통과. 하나라도 있으면 실패")
    void clean() {
        assertThat(new SettlementConsistencyReport(List.of(), List.of(), List.of()).isClean()).isTrue();
        assertThat(new SettlementConsistencyReport(List.of(1L), List.of(), List.of()).isClean()).isFalse();
        assertThat(new SettlementConsistencyReport(List.of(), List.of(2L), List.of()).isClean()).isFalse();
        assertThat(new SettlementConsistencyReport(List.of(), List.of(), List.of(3L)).isClean()).isFalse();
    }

    @Test
    @DisplayName("[conventions 10장] 로그 문장에는 ID만 들어간다")
    void describe() {
        assertThat(new SettlementConsistencyReport(List.of(1L, 2L), List.of(), List.of(3L)).describe())
                .isEqualTo("금액 불일치 정산 [1, 2], 정산 항목 없는 확정 주문 상품 [], 지급 불일치 정산 [3]");
    }
}