package com.ttak.common.money;

/**
 * 금액. 원 단위 정수 (POL-02).
 * 정산에서는 환불 차감, 이월 때문에 음수가 나올 수 있어서 음수를 허용한다.
 * 계산은 *Exact 메서드로 해서, long 범위를 넘으면 조용히 틀린 값이 되는 대신 예외가 난다 (S-08).
 * DB 저장·조회 변환은 common.mybatis.MoneyTypeHandler가 한다 (conventions.md 3장).
 */
public record Money(long value) {

    public static final Money ZERO = new Money(0);

    public static Money of(long value) {
        return new Money(value);
    }

    public Money plus(Money other) {
        return new Money(Math.addExact(value, other.value));
    }

    public Money minus(Money other) {
        return new Money(Math.subtractExact(value, other.value));
    }

    public Money times(int multiplier) {
        return new Money(Math.multiplyExact(value, multiplier));
    }

    /**
     * 부호를 바꾼다. 환불 차감 항목처럼 판매 금액을 음수로 기록할 때 쓴다.
     */
    public Money negate() {
        return new Money(Math.negateExact(value));
    }

    /**
     * 둘 중 큰 금액. 판매자별 배송비를 "가장 큰 배송비 하나"로 정할 때 쓴다 (POL-07, 9-2).
     * value()로 꺼내 비교하지 않으려고 둔다: value()는 DB 저장·응답 DTO로 내보낼 때만 꺼낸다 (conventions.md 3장)
     */
    public Money max(Money other) {
        return value >= other.value ? this : other;
    }

    public boolean isPositive() {
        return value > 0;
    }

    public boolean isNegative() {
        return value < 0;
    }
}