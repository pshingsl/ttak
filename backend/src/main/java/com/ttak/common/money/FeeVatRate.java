package com.ttak.common.money;

/**
 * 수수료 부가세율. bps 정수 (1000 = 10%). 0%로 시작한다 (POL-06).
 * FeeRate와 따로 둔 이유: 수수료율은 0%가 안 되지만(FeeRate 생성자), 부가세율은 0%가 정상값이다.
 */
public record FeeVatRate(int basisPoints) {

    private static final int ONE_HUNDRED_PERCENT = 10_000;

    public FeeVatRate {
        if (basisPoints < 0 || basisPoints > ONE_HUNDRED_PERCENT) {
            throw new IllegalArgumentException("부가세율은 0bps 이상 10,000bps 이하여야 합니다: " + basisPoints);
        }
    }

    /**
     * 수수료에 대한 부가세. 원 미만은 버린다 (10-4 결정: 수수료와 같은 규칙, 판매자에게 유리).
     * 예: 수수료 1,199원, 10% → 119.9 → 119원. 0%면 항상 0원.
     * 음수 수수료(환불 차감, P2)면 부가세도 음수이고, 크기는 같은 양수 수수료의 부가세와 같다 (FeeRate.feeOf와 같은 성질)
     */
    public Money vatOf(Money fee) {
        return new Money(Math.multiplyExact(fee.value(), basisPoints) / ONE_HUNDRED_PERCENT);
    }
}