package com.ttak.common.money;

/**
 * 수수료율. bps(basis point) 단위 정수. 1bps = 0.01%, 1200bps = 12% (POL-03).
 * 소수점 없이 정수로 저장해서 요율 계산에 오차가 생기지 않게 한다.
 * DB 저장·조회 변환은 common.mybatis.FeeRateTypeHandler가 한다 (conventions.md 3장).
 */
public record FeeRate(int basisPoints) {

    private static final int ONE_HUNDRED_PERCENT = 10_000;

    /**
     * 수수료율로 말이 되는 값인지만 검사한다 (0% 초과 100% 이하).
     * "30% 이하" 같은 정책 상한은 여기서 검사하지 않는다.
     * 정책 숫자는 설정값으로 바뀔 수 있어서, 수수료율을 등록하는 곳에서 설정값으로 검사한다 (conventions.md 16장).
     */
    public FeeRate {
        if (basisPoints <= 0 || basisPoints > ONE_HUNDRED_PERCENT) {
            throw new IllegalArgumentException(
                    "수수료율은 0bps 초과 10,000bps 이하여야 합니다: " + basisPoints);
        }
    }

    public static FeeRate ofBasisPoints(int basisPoints) {
        return new FeeRate(basisPoints);
    }

    /**
     * 금액에 대한 수수료. 원 미만은 버린다 (POL-04).
     * 음수 금액(환불 차감)이면 수수료도 음수로 나오고, 같은 양수 금액의 수수료와 크기가 같다.
     */
    public Money feeOf(Money amount) {
        return new Money(Math.multiplyExact(amount.value(), basisPoints) / ONE_HUNDRED_PERCENT);
    }
}