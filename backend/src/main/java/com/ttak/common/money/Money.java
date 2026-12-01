package com.ttak.common.money;

/*
* 금액. 원 단위 정수 (POL-02)
* 정산에서는 환불, 차감, 이월 때문에 음수가 나올 수 있어서 음수를 허용한다.
* 계산은 Exact 메서드로 해서 long 범위를 넘으면 조용히 틀린 값 대신 예외 발생(S-08)
* */
public record Money(long value) {

    public static final Money ZERO = new Money(0);

    public static Money of(long value) {
        return new Money(value);
    }

    public Money plus(Money money) {
        return new Money(Math.addExact(value, money.value));
    }

    public Money minus(Money money) {
        return new Money(Math.subtractExact(value, money.value));
    }

    public Money times(int multiplier) {
        return new Money(Math.multiplyExact(value, multiplier));
    }

    public Money negate() {
        return new Money(Math.negateExact(value));
    }

    public boolean isPositive() {
        return value > 0;
    }

    public boolean isNegative() {
        return value < 0;
    }
}
