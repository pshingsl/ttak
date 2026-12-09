package com.ttak.order.domain;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.UUID;

/**
 * 주문번호 = Toss에 보내는 orderId (FR-ORD-05). 서버만 만든다. 프론트가 보낸 값을 쓰지 않는다.
 *
 * 형식: ORD-yyyyMMdd-{UUID 32자리}  예) ORD-20261210-3f2a9c0b1d4e4f5a8b7c6d5e4f3a2b1c (45자)
 * - 날짜: 문의가 오면 "언제 주문"인지 번호만 보고 안다
 * - UUID: 순서 번호가 아니라서 남의 주문번호를 맞혀 볼 수 없다. 겹칠 확률은 사실상 0이고,
 *         겹쳐도 uk_payment_order_no가 막는다 (500, 약점 4)
 *
 * [UUID를 밖에서 받는 이유] 테스트에서 고정된 값으로 결과를 확인하려고 (conventions.md 11장: 무작위 값 쓰지 않음)
 */
public record OrderNo(String value) {

    /** Toss orderId 규칙. DB ck_payment_order_no와 같은 식 */
    public static final String TOSS_RULE = "^[A-Za-z0-9_-]{6,64}$";

    private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE;   // yyyyMMdd

    public OrderNo {
        if (value == null || !value.matches(TOSS_RULE)) {
            throw new IllegalArgumentException("Toss orderId 규칙에 맞지 않는 주문번호");
        }
    }

    public static OrderNo issue(LocalDate orderDate, UUID random) {
        Objects.requireNonNull(orderDate, "orderDate");
        String hex = random.toString().replace("-", "");   // 36자 → 32자
        return new OrderNo("ORD-" + orderDate.format(DATE) + "-" + hex);
    }
}