package com.ttak.order.domain;

import com.ttak.common.money.Money;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 주문서: 주문 줄들을 판매자별로 묶고 금액과 주문명을 정한다 (POL-01, POL-07, FR-ORD-02, 04).
 * DB도 Spring도 모른다. 서비스는 이 결과를 그대로 저장만 한다.
 *
 * 규칙
 * - 판매자별 묶음: 요청에 처음 나온 순서대로 (응답 sellerOrders의 순서)
 * - 판매자별 금액: SellerAmount (상품 금액 합, 배송비는 가장 큰 하나). 장바구니 화면(9-2)과 같은 계산
 * - 결제 금액: 판매자별 (상품 금액 + 배송비)의 합
 * - 주문명: 첫 줄 상품명 + " 외 N건" (Toss 결제창 표시). 100자를 넘으면 상품명을 자른다
 */
public final class OrderSheet {

    /** 한 번에 주문하는 줄 수 상한 (conventions.md 9장: 주문 생성 트랜잭션이 길어지지 않게) */
    public static final int MAX_LINES = 50;
    /** Toss orderName 최대 길이 (Toss 규칙. 정책 숫자가 아니라 외부 시스템의 제한) */
    public static final int MAX_ORDER_NAME_LENGTH = 100;

    private final List<SellerGroup> sellerGroups;
    private final Money totalAmount;
    private final String orderName;

    /** 판매자 한 명 몫. 그대로 seller_order 한 행 + order_item 여러 행이 된다 */
    public record SellerGroup(long sellerId, String sellerName, List<OrderSheetLine> lines, SellerAmount amount) {
    }

    private OrderSheet(List<SellerGroup> sellerGroups, Money totalAmount, String orderName) {
        this.sellerGroups = sellerGroups;
        this.totalAmount = totalAmount;
        this.orderName = orderName;
    }

    /** @param lines 요청 순서대로. 1 ~ MAX_LINES줄 (요청 검증이 먼저 막으므로 밖이면 코드 실수 → IllegalArgumentException) */
    public static OrderSheet of(List<OrderSheetLine> lines) {
        if (lines.isEmpty() || lines.size() > MAX_LINES) {
            throw new IllegalArgumentException("주문 줄 수가 1~" + MAX_LINES + "이 아닙니다: " + lines.size());
        }

        // 판매자별로 묶는다. LinkedHashMap: 처음 나온 순서를 지킨다
        Map<Long, List<OrderSheetLine>> bySeller = new LinkedHashMap<>();
        for (OrderSheetLine line : lines) {
            bySeller.computeIfAbsent(line.sellerId(), id -> new ArrayList<>()).add(line);
        }

        List<SellerGroup> groups = new ArrayList<>();
        Money total = Money.ZERO;
        for (List<OrderSheetLine> sellerLines : bySeller.values()) {
            SellerAmount amount = SellerAmount.of(sellerLines.stream().map(OrderSheetLine::toOrderLine).toList());
            OrderSheetLine first = sellerLines.get(0);
            groups.add(new SellerGroup(first.sellerId(), first.sellerName(), List.copyOf(sellerLines), amount));
            total = total.plus(amount.total());
        }
        return new OrderSheet(List.copyOf(groups), total, orderNameOf(lines));
    }

    /** 주문서의 주문명. 규칙은 orderName(...) 한 곳에 있다 */
    static String orderNameOf(List<OrderSheetLine> lines) {
        return orderName(lines.get(0).productName(), lines.size());
    }


    /**
     * "수제 가죽 지갑 외 2건". 한 줄이면 상품명만.
     * 100자를 넘으면 뒤의 " 외 N건"은 살리고 상품명을 줄인다 (몇 건인지가 더 중요한 정보).
     * 결제창(9-3)과 내 주문 목록·상세(9-6)가 같은 이름을 보여주도록 둘 다 이 메서드를 쓴다
     *
     * @param lineCount 주문 상품 줄 수 (1 이상)
     */
    public static String orderName(String firstProductName, int lineCount) {
        if (lineCount < 1) {
            throw new IllegalArgumentException("주문 상품이 없습니다");
        }
        if (lineCount == 1) {
            return cut(firstProductName, MAX_ORDER_NAME_LENGTH);
        }
        String suffix = " 외 " + (lineCount - 1) + "건";
        return cut(firstProductName, MAX_ORDER_NAME_LENGTH - suffix.length()) + suffix;
    }

    /** 앞에서 max 글자까지. 이모지처럼 두 칸짜리 글자의 가운데를 자르지 않는다 (깨진 글자가 Toss로 가지 않게) */
    private static String cut(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(max - 1)) ? max - 1 : max;
        return text.substring(0, end);
    }

    public List<SellerGroup> sellerGroups() {
        return sellerGroups;
    }

    public Money totalAmount() {
        return totalAmount;
    }

    public String orderName() {
        return orderName;
    }
}