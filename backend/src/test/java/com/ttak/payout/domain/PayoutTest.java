package com.ttak.payout.domain;

import com.ttak.common.money.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 지급 상태 전이 (state-machines.md 6장, T-50 ~ T-54) */
class PayoutTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 10, 0);

    @Test
    @DisplayName("[T-50 → T-51 → T-53] 지급 대기 → 진행 중 → 지급 완료(시각 기록)")
    void paid() {
        Payout payout = ready();

        payout.start(NOW);
        assertThat(payout.getStatus()).isEqualTo(PayoutStatus.IN_PROGRESS);
        payout.start(NOW.plusMinutes(30));   // 다음 실행에서 다시 불러도 그대로
        assertThat(payout.getStatus()).isEqualTo(PayoutStatus.IN_PROGRESS);

        payout.markPaid(NOW.plusSeconds(2), NOW.plusSeconds(3));
        assertThat(payout.getStatus()).isEqualTo(PayoutStatus.PAID);
        assertThat(payout.getPaidAt()).isEqualTo(NOW.plusSeconds(2));
    }

    @Test
    @DisplayName("[T-54] 진행 중 → 관리자 확인 대기")
    void waitingAdmin() {
        Payout payout = ready();
        payout.start(NOW);

        payout.waitForAdmin(NOW);

        assertThat(payout.getStatus()).isEqualTo(PayoutStatus.WAITING_ADMIN);
        assertThat(payout.getPaidAt()).isNull();
    }

    @Test
    @DisplayName("[상태 전이표] 시작 전에는 완료·대기로 못 가고, 완료된 지급은 다시 시작하지 않는다")
    void invalidTransitions() {
        Payout payout = ready();
        assertThatThrownBy(() -> payout.markPaid(NOW, NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> payout.waitForAdmin(NOW)).isInstanceOf(IllegalStateException.class);

        payout.start(NOW);
        payout.markPaid(NOW, NOW);
        assertThatThrownBy(() -> payout.start(NOW)).isInstanceOf(IllegalStateException.class);
    }

    private static Payout ready() {
        return Payout.ready(1L, 10L, Money.of(8_800), LocalDate.of(2026, 12, 16), NOW.minusDays(1));
    }
}