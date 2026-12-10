package com.ttak.order.domain;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/** 판매자별 주문 (ERD seller_order). 배송과 배송비의 단위 (POL-07). 배송 완료는 10-3에서 메서드로 추가 */
@Getter
public class SellerOrder {

    /**
     * 송장번호: 하이픈·공백을 지운 뒤 숫자 10~14자리 (10-2 결정).
     * 국내 주요 택배사 송장 길이(10~13자리)를 덮고, 주소·메모 같은 엉뚱한 값을 막는다. 요청 DTO의 @Pattern이 이 상수를 본다
     */
    public static final String TRACKING_NO_REGEX = "^[0-9]{10,14}$";

    private Long sellerOrderId;
    private Long paymentId;
    private Long sellerId;
    private Money itemAmount;
    private Money shippingFee;
    private SellerOrderStatus status;
    private Courier courier;
    private String trackingNo;
    private LocalDateTime shippedAt;
    private LocalDateTime deliveredAt;
    private String deliveredByType;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private SellerOrder() {
    }

    /** 주문서 생성. 결제 전 상태로 시작한다 (G-01). 금액은 OrderSheet가 계산한 SellerAmount 그대로 */
    public static SellerOrder pending(long paymentId, long sellerId, SellerAmount amount, LocalDateTime now) {
        Objects.requireNonNull(amount, "amount");
        SellerOrder order = new SellerOrder();
        order.paymentId = paymentId;
        order.sellerId = sellerId;
        order.itemAmount = amount.itemAmount();
        order.shippingFee = amount.shippingFee();
        order.status = SellerOrderStatus.PAYMENT_PENDING;
        order.createdAt = Objects.requireNonNull(now, "now");
        order.updatedAt = now;
        return order;
    }

    /**
     * T-13 발송 (FR-DLV-01). 결제 완료(PAID)에서만 된다.
     * 이미 발송했거나 결제 전·취소면 SELLER_ORDER_NOT_PAID (409).
     * 같은 값으로 다시 온 요청(더블클릭)은 이 메서드를 부르기 전에 isShippedWith로 걸러 성공으로 돌려준다 (서비스)
     */
    public void ship(Courier courier, String trackingNo, LocalDateTime now) {
        Objects.requireNonNull(courier, "courier");
        Objects.requireNonNull(trackingNo, "trackingNo");
        Objects.requireNonNull(now, "now");
        if (!status.canChangeTo(SellerOrderStatus.SHIPPED)) {   // PAID → SHIPPED만 허용 (state-machines.md T-13)
            throw new BusinessException(ErrorCode.SELLER_ORDER_NOT_PAID,
                    "sellerOrderId=" + sellerOrderId + ", status=" + status);
        }
        this.status = SellerOrderStatus.SHIPPED;
        this.courier = courier;
        this.trackingNo = trackingNo;
        this.shippedAt = now;
        this.updatedAt = now;
    }

    /**
     * 이미 같은 택배사·송장번호로 발송한 주문인가 (10-2 결정: 같은 값의 다시 요청은 200).
     * 발송(SHIPPED) 상태일 때만 참이다. 배송 완료 뒤에 같은 값이 와도 409 (발송 후 1일이 지나야 배송 완료라, 재시도일 수 없음)
     */
    public boolean isShippedWith(Courier courier, String trackingNo) {
        return status == SellerOrderStatus.SHIPPED
                && this.courier == courier
                && Objects.equals(this.trackingNo, trackingNo);
    }
}