package com.ttak.order.service;

import com.ttak.common.response.PageResponse;
import com.ttak.order.domain.PaymentStatus;
import com.ttak.order.domain.SellerOrderStatus;
import com.ttak.order.dto.OrderItemRow;
import com.ttak.order.dto.SellerOrderSummaryResponse;
import com.ttak.order.dto.SellerOrderSummaryRow;
import com.ttak.order.mapper.OrderItemMapper;
import com.ttak.order.mapper.SellerOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 판매자 주문 목록 (FR-DLV-03, api.md 4.9-1). 읽기만 한다.
 *
 * [보이는 주문] 결제된 주문만. 구매자 목록과 같은 PaymentStatus.visibleToBuyer()를 쓴다 (9-6, 10-1).
 * 결제창을 닫은 주문(PAYMENT_PENDING)과 결제 실패로 취소된 주문은 판매자가 할 일이 없어서 보이지 않는다.
 *
 * [배송지] SellerOrderStatus.revealsShippingAddress()가 참일 때만 (결제 완료, 발송). 그 밖에는 null (10-1 결정)
 */
@Service
@RequiredArgsConstructor
public class SellerOrderQueryService {

    private final SellerOrderMapper sellerOrderMapper;
    private final OrderItemMapper orderItemMapper;

    /**
     * @param status null이면 모든 상태. PAYMENT_PENDING은 컨트롤러가 미리 막는다 (넘어와도 결제 조건 때문에 0건)
     */
    @Transactional(readOnly = true)
    public PageResponse<SellerOrderSummaryResponse> getMyOrders(long sellerId, SellerOrderStatus status,
                                                                int page, int size) {
        List<PaymentStatus> paid = PaymentStatus.visibleToBuyer();
        long offset = (long) page * size;   // int끼리 곱하면 넘칠 수 있어서 long으로

        List<SellerOrderSummaryRow> rows = sellerOrderMapper.findSellerOrders(sellerId, status, paid, size, offset);
        Map<Long, List<OrderItemRow>> itemsBySellerOrder = itemsOf(rows);

        List<SellerOrderSummaryResponse> content = rows.stream()
                .map(row -> toResponse(row, itemsBySellerOrder.getOrDefault(row.sellerOrderId(), List.of())))
                .toList();
        long total = sellerOrderMapper.countSellerOrders(sellerId, status, paid);
        return PageResponse.of(content, page, size, total);
    }

    // =================================================================

    /**
     * 한 쪽의 주문 상품을 쿼리 한 번으로 읽어 판매자별 주문 ID로 묶는다.
     * 주문마다 따로 읽으면 20건이면 쿼리 21번이다 (N+1 문제). IN으로 한 번에 읽으면 2번(목록 + 상품)으로 끝난다.
     */
    private Map<Long, List<OrderItemRow>> itemsOf(List<SellerOrderSummaryRow> rows) {
        if (rows.isEmpty()) {
            return Map.of();   // 빈 IN ()은 SQL 문법 에러
        }
        List<Long> ids = rows.stream().map(SellerOrderSummaryRow::sellerOrderId).toList();
        // groupingBy의 기본 List는 들어온 순서를 지킨다 → 각 주문 안에서 order_item_id 순서
        return orderItemMapper.findBySellerOrderIds(ids).stream()
                .collect(Collectors.groupingBy(OrderItemRow::sellerOrderId));
    }

    private static SellerOrderSummaryResponse toResponse(SellerOrderSummaryRow row, List<OrderItemRow> items) {
        SellerOrderStatus status = SellerOrderStatus.valueOf(row.status());

        // 규칙은 domain이 정하고 여기서는 따르기만 한다 (10-1 결정: 배송 완료 전까지만)
        SellerOrderSummaryResponse.ShippingAddressResponse address = status.revealsShippingAddress()
                ? new SellerOrderSummaryResponse.ShippingAddressResponse(row.receiverName(), row.receiverPhone(),
                row.zipCode(), row.address(), row.addressDetail())
                : null;

        return new SellerOrderSummaryResponse(
                row.sellerOrderId(), row.orderNo(), row.status(), row.itemAmount(), row.shippingFee(),
                row.paidAt(), row.courier(), row.trackingNo(), row.shippedAt(), row.deliveredAt(),
                address,
                items.stream()
                        .map(item -> new SellerOrderSummaryResponse.Item(item.orderItemId(), item.productId(),
                                item.productName(), item.unitPrice(), item.quantity(), item.amount(),
                                item.status(), item.confirmedAt()))
                        .toList());
    }
}