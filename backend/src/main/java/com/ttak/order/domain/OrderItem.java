package com.ttak.order.domain;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.FeeRate;
import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 주문 상품 (ERD order_item). 수수료 계산·구매 확정·환불의 단위.
 * 이름·가격·카테고리·요율·판매자를 주문 시점 값으로 복사한다 (POL-05). 정산은 이 행만 본다.
 */
@Getter
public class OrderItem {

    private Long orderItemId;
    private Long sellerOrderId;
    private Long sellerId;
    private Long productId;
    private String productName;
    private Money unitPrice;
    private int quantity;
    private Money amount;
    private Long categoryId;
    private FeeRate feeRate;
    private OrderItemStatus status;
    private LocalDateTime autoConfirmAt;
    private LocalDateTime confirmedAt;
    private LocalDateTime confirmProcessedAt;
    private ConfirmType  confirmType;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private OrderItem() {
    }

    /**
     * 주문서의 한 줄을 그 판매자별 주문 아래에 만든다.
     * sellerId는 줄(=상품)의 판매자다. 판매자별 주문의 판매자와 다르면 복합 외래 키가 막는다 (9-1 약점 2)
     */
    public static OrderItem ordered(long sellerOrderId, OrderSheetLine line, LocalDateTime now) {
        OrderItem item = new OrderItem();
        item.sellerOrderId = sellerOrderId;
        item.sellerId = line.sellerId();
        item.productId = line.productId();
        item.productName = line.productName();
        item.unitPrice = line.unitPrice();
        item.quantity = line.quantity();
        item.amount = line.toOrderLine().amount();   // = unitPrice × quantity (ck_order_item_amount)
        item.categoryId = line.categoryId();
        item.feeRate = line.feeRate();
        item.status = OrderItemStatus.ORDERED;
        item.createdAt = Objects.requireNonNull(now, "now");
        item.updatedAt = now;
        return item;
    }


    /**
     * T-21 구매자의 구매 확정 (FR-CNF-01). 규칙상 확정 시각 = 처리 시각 = 지금 (POL-09).
     *  - 판매자별 주문이 배송 완료(DELIVERED)가 아님: 409 ORDER_ITEM_NOT_DELIVERED
     *  - 주문됨(ORDERED)이 아님 (환불 요청 중·환불됨, P2): 409 ORDER_ITEM_REFUND_IN_PROGRESS
     * 이미 확정된 상품(CONFIRMED)은 서비스가 isConfirmed로 먼저 걸러 200으로 돌려준다 (10-4 결정)
     *
     * @param sellerOrderStatus 이 상품이 속한 판매자별 주문의 지금 상태 (배송은 판매자별 주문 단위)
     */
    public void confirmManually(SellerOrderStatus sellerOrderStatus, LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        if (sellerOrderStatus != SellerOrderStatus.DELIVERED) {
            throw new BusinessException(ErrorCode.ORDER_ITEM_NOT_DELIVERED,
                    "orderItemId=" + orderItemId + ", sellerOrderStatus=" + sellerOrderStatus);
        }
        if (status != OrderItemStatus.ORDERED) {   // ORDERED → CONFIRMED만 허용 (T-21)
            throw new BusinessException(ErrorCode.ORDER_ITEM_REFUND_IN_PROGRESS,
                    "orderItemId=" + orderItemId + ", status=" + status);
        }
        this.status = OrderItemStatus.CONFIRMED;
        this.confirmedAt = now;
        this.confirmProcessedAt = now;
        this.confirmType = ConfirmType.MANUAL;
        this.updatedAt = now;
    }

    /** 이미 구매 확정됐는가 (구매자 확정·자동 확정 모두). 다시 온 요청은 200, 처음 값 그대로 (10-4 결정) */
    public boolean isConfirmed() {
        return status == OrderItemStatus.CONFIRMED;
    }

    /**
     * 자동 구매 확정 대상인가 (T-22 조건, FR-CNF-02): 주문됨(ORDERED)이고 자동 확정 예정 시각이 기준 시각 이하.
     * 배치가 대상을 고른 뒤 잠그기 전에 구매자가 먼저 확정했으면 여기서 거짓이 되어 건너뛴다.
     *
     * @param cutoff 기준 시각 = 실행 인자 targetDate의 00:00 (배치는 "지금"을 구하지 않는다, POL-28)
     */
    public boolean isAutoConfirmableAt(LocalDateTime cutoff) {
        Objects.requireNonNull(cutoff, "cutoff");
        return status == OrderItemStatus.ORDERED
                && autoConfirmAt != null
                && !autoConfirmAt.isAfter(cutoff);
    }

    /**
     * T-22 자동 구매 확정 (FR-CNF-02, FR-CNF-03, POL-09).
     * 확정 시각 = 규칙상 시각(auto_confirm_at), 처리 시각 = 실제로 처리한 시각. 배치가 늦게 돌아도 확정 시각은 바뀌지 않는다.
     * 판매자별 주문이 배송 완료가 아니면 409 ORDER_ITEM_NOT_DELIVERED (자동 확정 시각은 배송 완료 때만 생겨서, 나면 데이터가 어긋난 것)
     * 부르기 전에 isAutoConfirmableAt으로 대상인지 확인한다
     */
    public void confirmAutomatically(SellerOrderStatus sellerOrderStatus, LocalDateTime processedAt) {
        Objects.requireNonNull(processedAt, "processedAt");
        if (status != OrderItemStatus.ORDERED || autoConfirmAt == null) {
            throw new IllegalStateException("자동 확정 대상이 아님: orderItemId=" + orderItemId + ", status=" + status);
        }
        if (sellerOrderStatus != SellerOrderStatus.DELIVERED) {
            throw new BusinessException(ErrorCode.ORDER_ITEM_NOT_DELIVERED,
                    "orderItemId=" + orderItemId + ", sellerOrderStatus=" + sellerOrderStatus);
        }
        this.status = OrderItemStatus.CONFIRMED;
        this.confirmedAt = autoConfirmAt;
        this.confirmProcessedAt = processedAt;
        this.confirmType = ConfirmType.AUTO;
        this.updatedAt = processedAt;
    }
}