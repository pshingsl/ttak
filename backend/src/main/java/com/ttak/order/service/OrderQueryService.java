package com.ttak.order.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.response.PageResponse;
import com.ttak.order.domain.OrderSheet;
import com.ttak.order.domain.OrderProgress;
import com.ttak.order.domain.Payment;
import com.ttak.order.domain.PaymentStatus;
import com.ttak.order.dto.OrderDetailResponse;
import com.ttak.order.dto.OrderItemRow;
import com.ttak.order.dto.OrderSummaryResponse;
import com.ttak.order.dto.OrderSummaryRow;
import com.ttak.order.dto.SellerOrderRow;
import com.ttak.order.mapper.OrderItemMapper;
import com.ttak.order.mapper.PaymentMapper;
import com.ttak.order.mapper.SellerOrderMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 구매자의 내 주문 목록·상세 (FR-ORD-08, api.md 4.8-1, 4.8-2). 읽기만 한다.
 * 보이는 결제는 Payment.isVisibleToBuyer()가 정한다: 결제된 주문 + 결과 모름(READY + 키) (9-6 결정, 2026-12-25 결정).
 * 목록 SQL(PaymentMapper.xml buyerOrdersWhere)에도 같은 조건이 있다.
 */
@Service
@RequiredArgsConstructor
public class OrderQueryService {

    private final PaymentMapper paymentMapper;
    private final SellerOrderMapper sellerOrderMapper;
    private final OrderItemMapper orderItemMapper;

    @Transactional(readOnly = true)
    public PageResponse<OrderSummaryResponse> getMyOrders(long memberId, int page, int size) {
        List<PaymentStatus> visible = PaymentStatus.visibleToBuyer();
        long offset = (long) page * size;   // int끼리 곱하면 넘칠 수 있어서 long으로

        List<OrderSummaryResponse> content = paymentMapper.findBuyerOrders(memberId, visible, size, offset).stream()
                .map(OrderQueryService::toSummary)
                .toList();
        long total = paymentMapper.countBuyerOrders(memberId, visible);
        return PageResponse.of(content, page, size, total);
    }

    /**
     * 내 주문 상세. 없거나, 남의 것이거나, 보이지 않는 결제(결제창을 닫은 READY, FAILED)면 모두 같은 404
     */
    @Transactional(readOnly = true)
    public OrderDetailResponse getMyOrder(long memberId, long paymentId) {
        Payment payment = paymentMapper.findByIdAndMemberId(paymentId, memberId)
                .filter(Payment::isVisibleToBuyer)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND, "paymentId=" + paymentId));

        List<OrderItemRow> items = orderItemMapper.findByPaymentId(paymentId);   // order_item_id 순서
        if (items.isEmpty()) {
            // 결제에는 주문 상품이 최소 하나 있다 (9-3 한 트랜잭션). 없으면 데이터가 깨진 것
            throw new IllegalStateException("주문 상품이 없는 결제: paymentId=" + paymentId);
        }
        // 판매자별 주문 ID로 묶는다. LinkedHashMap: order_item_id 순서를 지킨다
        Map<Long, List<OrderItemRow>> itemsBySellerOrder = items.stream()
                .collect(Collectors.groupingBy(OrderItemRow::sellerOrderId, LinkedHashMap::new, Collectors.toList()));

        List<OrderDetailResponse.SellerOrderDetail> sellerOrders = sellerOrderMapper.findDetailsByPaymentId(paymentId)
                .stream()
                .map(row -> toSellerOrderDetail(row, itemsBySellerOrder.getOrDefault(row.sellerOrderId(), List.of())))
                .toList();

        return new OrderDetailResponse(
                payment.getPaymentId(),
                payment.getOrderNo(),
                OrderSheet.orderName(items.get(0).productName(), items.size()),
                payment.getStatus().name(),
                payment.getTotalAmount().value(),
                payment.getCreatedAt(),
                payment.getApprovedAt(),
                new OrderDetailResponse.ShippingAddressResponse(payment.getReceiverName(), payment.getReceiverPhone(),
                        payment.getZipCode(), payment.getAddress(), payment.getAddressDetail()),
                sellerOrders);
    }

    // =================================================================

    private static OrderSummaryResponse toSummary(OrderSummaryRow row) {
        // 진행 상태: 가장 뒤처진 판매자 주문 기준 (OrderProgress, 2026-12-24 결정)
        OrderProgress progress = OrderProgress.of(PaymentStatus.valueOf(row.status()), row.paidCount(),
                row.shippedCount(), row.deliveredCount(), row.confirmableCount());
        return new OrderSummaryResponse(row.paymentId(), row.orderNo(),
                OrderSheet.orderName(row.firstProductName(), row.itemCount()),   // 결제창과 같은 이름
                row.status(), row.totalAmount(), row.orderedAt(), row.approvedAt(),
                progress.name(), row.confirmableCount());
    }

    private static OrderDetailResponse.SellerOrderDetail toSellerOrderDetail(SellerOrderRow row,
                                                                             List<OrderItemRow> items) {
        return new OrderDetailResponse.SellerOrderDetail(
                row.sellerOrderId(), row.sellerName(), row.status(), row.itemAmount(), row.shippingFee(),
                row.courier(), row.trackingNo(), row.shippedAt(), row.deliveredAt(),
                items.stream()
                        .map(item -> new OrderDetailResponse.OrderItemDetail(
                                item.orderItemId(), item.productId(), item.productName(), item.unitPrice(),
                                item.quantity(), item.amount(), item.status(),
                                item.autoConfirmAt(), item.confirmedAt()))
                        .toList());
    }
}
