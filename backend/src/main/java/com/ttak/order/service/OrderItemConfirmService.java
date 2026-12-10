package com.ttak.order.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.order.domain.OrderItem;
import com.ttak.order.domain.SellerOrder;
import com.ttak.order.dto.OrderItemConfirmResponse;
import com.ttak.order.mapper.OrderItemMapper;
import com.ttak.order.mapper.SellerOrderMapper;
import com.ttak.settlement.dto.ConfirmedOrderItem;
import com.ttak.settlement.service.SettlementItemService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 구매 확정 (FR-CNF-01, FR-CNF-05, api.md 4.11, T-21 + T-30).
 *
 * [한 트랜잭션] 주문 상품 확정 + 판매 항목 + (첫 확정이면) 배송비 항목. 하나라도 실패하면 모두 되돌린다.
 * 확정은 됐는데 정산 항목이 없으면 판매자가 돈을 못 받는다.
 *
 * [잠금 순서] 주문 상품 → 판매자별 주문. 자동 확정 배치(10-5)도 같은 순서로 잠가야 서로 엇갈려 기다리는 교착이 생기지 않는다.
 *  - 주문 상품 잠금: 같은 상품의 두 확정(더블클릭, 구매자 vs 배치)을 한 줄로 세운다
 *  - 판매자별 주문 잠금: 같은 주문의 다른 상품이 동시에 확정될 때 배송비 항목 INSERT를 한 줄로 세운다 (POL-07)
 */
@Service
@RequiredArgsConstructor
public class OrderItemConfirmService {

    private final OrderItemMapper orderItemMapper;
    private final SellerOrderMapper sellerOrderMapper;
    private final SettlementItemService settlementItemService;   // 다른 기능은 서비스로 (CLAUDE.md)
    private final Clock clock;

    /**
     *  - 없거나 내 주문이 아님: 404 ORDER_ITEM_NOT_FOUND
     *  - 이미 확정됨(자동 확정 포함): 200, 처음 값 그대로. 정산 항목도 다시 만들지 않는다 (10-4 결정)
     *  - 배송 완료 전: 409 ORDER_ITEM_NOT_DELIVERED
     */
    @Transactional
    public OrderItemConfirmResponse confirmByBuyer(long memberId, long orderItemId) {
        OrderItem item = orderItemMapper.findMineForUpdate(orderItemId, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_ITEM_NOT_FOUND, "orderItemId=" + orderItemId));
        if (item.isConfirmed()) {
            return toResponse(item);
        }

        SellerOrder sellerOrder = sellerOrderMapper.findByIdForUpdate(item.getSellerOrderId())
                .orElseThrow(() -> new IllegalStateException("주문 상품의 판매자별 주문이 없음: " + orderItemId));

        LocalDateTime now = LocalDateTime.now(clock);
        item.confirmManually(sellerOrder.getStatus(), now);   // 규칙은 도메인 (배송 완료, ORDERED)
        if (orderItemMapper.confirm(item) == 0) {
            // 잠근 행이라 사이에 바뀔 수 없다. 0이면 잠금이 빠졌거나 데이터가 깨진 것 → 되돌린다
            throw new IllegalStateException("잠근 주문 상품의 확정 UPDATE가 0행: orderItemId=" + orderItemId);
        }

        // T-30. 금액은 주문 상품에 저장된 주문 시점 값 (POL-05). value()는 다른 기능에 넘기는 DTO라서 꺼낸다
        settlementItemService.recordConfirmation(new ConfirmedOrderItem(
                item.getSellerId(), item.getSellerOrderId(), orderItemId,
                item.getAmount().value(), item.getFeeRate().basisPoints(),
                sellerOrder.getShippingFee().value(), item.getConfirmedAt()));
        return toResponse(item);
    }

    private static OrderItemConfirmResponse toResponse(OrderItem item) {
        return new OrderItemConfirmResponse(item.getOrderItemId(), item.getStatus().name(), item.getConfirmedAt());
    }
}