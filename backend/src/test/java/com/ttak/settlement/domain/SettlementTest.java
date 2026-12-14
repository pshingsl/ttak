package com.ttak.settlement.domain;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.FeeRate;
import com.ttak.common.money.FeeVatRate;
import com.ttak.common.money.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 정산 1차 확정의 합계 계산 (T-40, POL-16)과 2차 확정 (T-41, POL-17) */
class SettlementTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 2, 0);
    private static final SettlementPeriod PERIOD = new SettlementPeriod(
            LocalDateTime.of(2026, 12, 7, 0, 0), LocalDateTime.of(2026, 12, 14, 0, 0));
    private static final long SELLER = 10L;

    @Test
    @DisplayName("[T-40] 판매 10,000(12%) + 판매 20,000(12%) + 배송비 3,000 → 판매 33,000, 수수료 3,600, 최종 29,400, PENDING")
    void firstConfirm() {
        Settlement settlement = Settlement.firstConfirm(SELLER, PERIOD,
                List.of(sale(10_000), sale(20_000), shipping(3_000)), NOW);

        assertThat(settlement.getStatus()).isEqualTo(SettlementStatus.PENDING);
        assertThat(settlement.getSellerId()).isEqualTo(SELLER);
        assertThat(settlement.getPeriodStart()).isEqualTo(PERIOD.start());
        assertThat(settlement.getPeriodEnd()).isEqualTo(PERIOD.end());
        assertThat(settlement.getTotalSaleAmount()).isEqualTo(Money.of(33_000));
        assertThat(settlement.getTotalFeeAmount()).isEqualTo(Money.of(3_600));
        assertThat(settlement.getTotalFeeVatAmount()).isEqualTo(Money.ZERO);
        assertThat(settlement.getTotalAdjustmentAmount()).isEqualTo(Money.ZERO);
        assertThat(settlement.getCarryOverAmount()).isEqualTo(Money.ZERO);
        assertThat(settlement.getPayoutAmount()).isEqualTo(Money.of(29_400));   // 8,800 + 17,600 + 3,000
        assertThat(settlement.getFirstConfirmedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("[POL-16] 넣을 항목이 없으면 정산을 만들지 않는다 (판매가 없는 판매자는 P1에서 정산 없음)")
    void requiresItems() {
        assertThatThrownBy(() -> Settlement.firstConfirm(SELLER, PERIOD, List.of(), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[판매자 일치] 다른 판매자의 항목이 섞이면 거부 (남의 판매 대금을 정산하지 않음)")
    void rejectsOtherSellersItem() {
        SettlementItem others = SettlementItem.forSale(99L, 1L, Money.of(10_000), FeeRate.ofBasisPoints(1_200),
                new FeeVatRate(0), NOW, PERIOD.start(), NOW);

        assertThatThrownBy(() -> Settlement.firstConfirm(SELLER, PERIOD, List.of(sale(10_000), others), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[11-0 결정] 실패 기록의 오류 내용은 예외 종류 + 우리 에러 코드만")
    void failureDescription() {
        assertThat(SettlementFailure.describe(new BusinessException(ErrorCode.SELLER_NOT_FOUND, "sellerId=1")))
                .isEqualTo("BusinessException SELLER_NOT_FOUND");
        assertThat(SettlementFailure.describe(new IllegalStateException("계좌 1234-5678 값 포함")))
                .isEqualTo("IllegalStateException");   // 메시지(값)는 남기지 않는다
    }

    @Test
    @DisplayName("[T-41, POL-17] 2차 확정: 계좌·지급일을 고정하고 CONFIRMED. 금액은 그대로")
    void secondConfirm() {
        Settlement settlement = Settlement.firstConfirm(SELLER, PERIOD, List.of(sale(10_000)), NOW);
        byte[] enc = new byte[30];
        LocalDateTime tuesday = LocalDateTime.of(2026, 12, 15, 2, 0);

        settlement.secondConfirm("004", enc, "000-***-***123", "테스트예금주", LocalDate.of(2026, 12, 16), tuesday);

        assertThat(settlement.getStatus()).isEqualTo(SettlementStatus.CONFIRMED);
        assertThat(settlement.getBankCode()).isEqualTo("004");
        assertThat(settlement.getAccountNumberEnc()).isSameAs(enc);   // 복호화하지 않고 그대로 복사
        assertThat(settlement.getAccountNumberMasked()).isEqualTo("000-***-***123");   // 화면용 가린 값도 복사 (12-5)
        assertThat(settlement.getAccountHolder()).isEqualTo("테스트예금주");
        assertThat(settlement.getPayoutDate()).isEqualTo(LocalDate.of(2026, 12, 16));
        assertThat(settlement.getSecondConfirmedAt()).isEqualTo(tuesday);
        assertThat(settlement.getPayoutAmount()).isEqualTo(Money.of(8_800));
    }

    @Test
    @DisplayName("[T-41] PENDING이 아니면(이미 CONFIRMED) 다시 2차 확정하지 않는다")
    void secondConfirmOnlyOnce() {
        Settlement settlement = Settlement.firstConfirm(SELLER, PERIOD, List.of(sale(10_000)), NOW);
        settlement.secondConfirm("004", new byte[30], "000-***-***123", "테스트예금주", LocalDate.of(2026, 12, 16), NOW);

        assertThatThrownBy(() -> settlement.secondConfirm("004", new byte[30], "000-***-***123", "테스트예금주",
                LocalDate.of(2026, 12, 16), NOW))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("[T-44] 지급 완료: CONFIRMED만 PAID로. PENDING이면 예외")
    void markPaid() {
        Settlement pending = Settlement.firstConfirm(SELLER, PERIOD, List.of(sale(10_000)), NOW);
        assertThatThrownBy(() -> pending.markPaid(NOW)).isInstanceOf(IllegalStateException.class);

        pending.secondConfirm("004", new byte[30], "000-***-***123", "테스트예금주", LocalDate.of(2026, 12, 16), NOW);
        pending.markPaid(NOW.plusDays(1));

        assertThat(pending.getStatus()).isEqualTo(SettlementStatus.PAID);
        assertThat(pending.getPayoutAmount()).isEqualTo(Money.of(8_800));   // 금액은 그대로
        assertThatThrownBy(() -> pending.markPaid(NOW)).isInstanceOf(IllegalStateException.class);
    }

    private static SettlementItem sale(long amount) {
        return SettlementItem.forSale(SELLER, 1L, Money.of(amount), FeeRate.ofBasisPoints(1_200), new FeeVatRate(0),
                NOW, PERIOD.start(), NOW);
    }

    private static SettlementItem shipping(long amount) {
        return SettlementItem.forShippingFee(SELLER, 1L, Money.of(amount), NOW, PERIOD.start(), NOW);
    }
}