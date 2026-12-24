package com.ttak.order.domain;

import com.ttak.common.exception.ErrorCode;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.money.Money;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 결제 1건 (ERD payment). 9-3은 만들기만 한다. 승인·실패는 9-5에서 메서드로 추가한다 (setter 없음).
 * 배송지 칸은 개인정보다. 이 객체를 통째로 로그에 남기지 않는다 (Lombok @ToString을 붙이지 않음).
 */
@Getter
public class Payment {

    private Long paymentId;
    private String orderNo;
    private Long memberId;
    private Money totalAmount;
    private String receiverName;
    private String receiverPhone;
    private String zipCode;
    private String address;
    private String addressDetail;
    private String pgPaymentKey;
    private PaymentStatus status;
    private LocalDateTime approvedAt;
    private String failureCode;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** MyBatis 전용 */
    private Payment() {
    }

    /** 주문서 생성 (T-01). 결제 대기 상태로 시작한다 */
    public static Payment ready(OrderNo orderNo, long memberId, Money totalAmount, ShippingAddress shippingAddress,
                                LocalDateTime now) {
        Objects.requireNonNull(totalAmount, "totalAmount");
        if (!totalAmount.isPositive()) {
            // 상품 가격이 100원 이상이라 생길 수 없다. 생기면 계산 실수 (ck_payment_total_amount도 막음)
            throw new IllegalArgumentException("결제 금액은 0보다 커야 합니다");
        }
        Payment payment = new Payment();
        payment.orderNo = orderNo.value();
        payment.memberId = memberId;
        payment.totalAmount = totalAmount;
        payment.receiverName = shippingAddress.receiverName();
        payment.receiverPhone = shippingAddress.receiverPhone();
        payment.zipCode = shippingAddress.zipCode();
        payment.address = shippingAddress.address();
        payment.addressDetail = shippingAddress.addressDetail();
        payment.status = PaymentStatus.READY;
        payment.createdAt = Objects.requireNonNull(now, "now");
        payment.updatedAt = now;
        return payment;
    }

    /** payment.failure_code VARCHAR(100) */
    private static final int MAX_FAILURE_CODE_LENGTH = 100;

    /**
     * 승인 요청을 어떻게 처리할지 정한다 (api.md 4.8 2~4단계). 규칙을 어기면 예외.
     *
     * 순서가 중요하다
     *   1. 이미 승인됨 → 같은 키면 그 결과 (금액은 보지 않는다: 이미 Toss가 이 금액으로 승인했다)
     *   2. 이미 실패함 → 409. 새로 주문해야 한다
     *   3. 금액이 다름 → 409 (FR-ORD-04). Toss를 부르기 전에 막는다
     *   4. 키가 저장돼 있는데 다른 키 → 409 (9-4 약점 2). 같은 주문번호 = 같은 멱등키라 Toss가 무엇을 돌려줄지 모른다
     */
    public ConfirmDecision decideConfirm(String requestPaymentKey, Money requestAmount) {
        switch (status) {
            case APPROVED -> {
                if (requestPaymentKey.equals(pgPaymentKey)) {
                    return ConfirmDecision.ALREADY_APPROVED;
                }
                throw new BusinessException(ErrorCode.PAYMENT_KEY_MISMATCH, "orderNo=" + orderNo);
            }
            case FAILED -> throw new BusinessException(ErrorCode.PAYMENT_ALREADY_FAILED, "orderNo=" + orderNo);
            case READY -> {
                // 아래에서 판단
            }
            // P1에는 없는 상태. 생기면 환불(P2)을 만들 때 이 메서드도 고쳐야 한다는 신호
            default -> throw new IllegalStateException("승인 요청을 처리할 수 없는 상태: " + status + ", orderNo=" + orderNo);
        }

        if (!totalAmount.equals(requestAmount)) {
            throw new BusinessException(ErrorCode.PAYMENT_AMOUNT_MISMATCH, "orderNo=" + orderNo);
        }
        if (pgPaymentKey == null) {
            return ConfirmDecision.REQUEST_APPROVAL;
        }
        if (!pgPaymentKey.equals(requestPaymentKey)) {
            throw new BusinessException(ErrorCode.PAYMENT_KEY_MISMATCH, "orderNo=" + orderNo);
        }
        return ConfirmDecision.LOOKUP_FIRST;
    }

    /**
     * 결과 모름 (POL-39): 승인 요청 전에 키를 저장했는데(5단계), 승인·실패가 정해지지 않은 결제.
     * Toss에서 돈이 나갔을 수도 있다. 결제창을 닫은 READY는 키가 없어서 여기에 들지 않는다.
     * SQL에도 같은 조건이 있다 (PaymentMapper.xml buyerOrdersWhere). 바꾸면 둘 다 바꾼다
     */
    public boolean isUnknownResult() {
        return status == PaymentStatus.READY && pgPaymentKey != null;
    }

    /**
     * 구매자의 "내 주문"에 보이는가 (api.md 4.8-1, 9-6 결정 + 2026-12-25 결정).
     * 결제된 주문(PaymentStatus.isVisibleToBuyer) + 결과 모름. P1에는 결제 대사(P2 FR-REC-01)가 없어서,
     * 결과 모름 결제를 숨기면 돈은 나갔는데 아무도 모르는 주문이 생긴다. 보여주고 구매자가 다시 확인하게 한다
     */
    public boolean isVisibleToBuyer() {
        return status.isVisibleToBuyer() || isUnknownResult();
    }

    /**
     * 주문 내역에서 "결제 확인"을 눌렀을 때 (FR-ORD-10, api.md 4.8-3). 요청 값 없이 저장된 키·금액으로 확인한다.
     *   이미 승인됨 → 그 결과 (Toss를 부르지 않음)
     *   결과 모름   → Toss 조회부터 (승인 요청의 4단계와 같은 길)
     *   키 없는 READY(결제창을 닫음) → 409: Toss에 물어볼 결제가 없다
     *   실패함      → 409: 새로 주문해야 한다
     */
    public ConfirmDecision decideRecheck() {
        return switch (status) {
            case APPROVED -> ConfirmDecision.ALREADY_APPROVED;
            case FAILED -> throw new BusinessException(ErrorCode.PAYMENT_ALREADY_FAILED, "orderNo=" + orderNo);
            case READY -> {
                if (pgPaymentKey == null) {
                    throw new BusinessException(ErrorCode.PAYMENT_NOT_CHECKABLE, "orderNo=" + orderNo);
                }
                yield ConfirmDecision.LOOKUP_FIRST;
            }
            // P1에는 없는 상태 (환불 P2). 생기면 이 메서드도 고쳐야 한다는 신호
            default -> throw new IllegalStateException("다시 확인할 수 없는 상태: " + status + ", orderNo=" + orderNo);
        };
    }

    /** 승인 요청 "직전"에 Toss 결제 키를 저장한다 (POL-39 1번). 결제 대기이고 키가 없을 때만 */
    public void attachPaymentKey(String paymentKey, LocalDateTime now) {
        if (status != PaymentStatus.READY || pgPaymentKey != null) {
            throw new IllegalStateException("키를 저장할 수 없는 결제: status=" + status + ", orderNo=" + orderNo);
        }
        this.pgPaymentKey = Objects.requireNonNull(paymentKey, "paymentKey");
        this.updatedAt = now;
    }

    /** T-02 승인. 승인 시각은 Toss 응답 값 (POL-25) */
    public void approve(LocalDateTime pgApprovedAt, LocalDateTime now) {
        changeStatus(PaymentStatus.APPROVED);
        if (pgPaymentKey == null) {
            throw new IllegalStateException("키 없이 승인할 수 없음 (ck_payment_approved): orderNo=" + orderNo);
        }
        this.approvedAt = Objects.requireNonNull(pgApprovedAt, "pgApprovedAt");
        this.updatedAt = now;
    }

    /** T-03 실패. code는 Toss 에러 코드 또는 우리 코드(TTAK_...) */
    public void fail(String code, LocalDateTime now) {
        changeStatus(PaymentStatus.FAILED);
        this.failureCode = code.length() > MAX_FAILURE_CODE_LENGTH ? code.substring(0, MAX_FAILURE_CODE_LENGTH) : code;
        this.updatedAt = now;
    }

    private void changeStatus(PaymentStatus next) {
        if (!status.canChangeTo(next)) {
            throw new IllegalStateException("결제 상태 전이 불가: " + status + " → " + next + ", orderNo=" + orderNo);
        }
        this.status = next;
    }
}
