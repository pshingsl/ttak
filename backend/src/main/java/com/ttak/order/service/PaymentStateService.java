package com.ttak.order.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.order.domain.OrderNo;
import com.ttak.order.domain.Payment;
import com.ttak.order.domain.PaymentStatus;
import com.ttak.order.mapper.CartItemMapper;
import com.ttak.order.mapper.PaymentMapper;
import com.ttak.order.mapper.SellerOrderMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 결제 승인 중 DB를 바꾸는 짧은 트랜잭션들 (api.md 4.8의 [짧은 트랜잭션], [새 트랜잭션]).
 * PaymentConfirmService가 Toss 호출 앞뒤에서 부른다. 이 클래스는 Toss를 모른다.
 *
 * 메서드마다 트랜잭션이 따로라서, 메서드가 끝나면 커밋된다.
 * 그래서 fail()이 끝난 뒤 PaymentConfirmService가 502를 던져도 FAILED 기록은 남는다 (conventions.md 6장).
 */
@Service
@RequiredArgsConstructor
public class PaymentStateService {

    private static final Logger log = LoggerFactory.getLogger(PaymentStateService.class);

    private final PaymentMapper paymentMapper;
    private final SellerOrderMapper sellerOrderMapper;
    private final CartItemMapper cartItemMapper;
    private final Clock clock;

    /** 내 결제. 없거나 남의 것이면 404 */
    @Transactional(readOnly = true)
    public Payment findMine(long memberId, OrderNo orderNo) {
        return paymentMapper.findByOrderNoAndMemberId(orderNo.value(), memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND, "orderNo=" + orderNo.value()));
    }

    /** 내 결제 (결제 번호로). 없거나 남의 것이면 404 (주문 내역의 "결제 확인", api.md 4.8-3) */
    @Transactional(readOnly = true)
    public Payment findMineById(long memberId, long paymentId) {
        return paymentMapper.findByIdAndMemberId(paymentId, memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAYMENT_NOT_FOUND, "paymentId=" + paymentId));
    }

    /**
     * 승인 요청 직전 키 저장 (POL-39 1번). 이 트랜잭션이 끝나야(커밋) Toss를 부른다.
     * 0행 = 같은 결제의 다른 요청이 먼저 키를 저장했거나 상태를 바꿨다.
     * 여기서 다시 판단하지 않고 "확인 중"으로 돌려보낸다: 다시 요청이 오면 처음부터(decideConfirm) 정확히 판단된다.
     */
    @Transactional
    public Payment attachPaymentKey(Payment payment, String paymentKey) {
        payment.attachPaymentKey(paymentKey, now());
        if (paymentMapper.attachPaymentKey(payment) == 0) {
            throw new BusinessException(ErrorCode.PG_TIMEOUT, "동시 승인 요청: orderNo=" + payment.getOrderNo());
        }
        return payment;
    }

    /**
     * T-02 + T-11 + 장바구니 비우기를 한 트랜잭션에서 (api.md 4.8 7단계).
     * 여기서 오류가 나면 전부 되돌아가고 결제는 "READY + 키 저장됨"으로 남는다.
     * 구매자가 다시 요청하면 Toss 조회(LOOKUP_FIRST)로 승인을 확인하고 이 메서드를 다시 부른다 (스스로 회복).
     */
    @Transactional
    public Payment approve(Payment payment, LocalDateTime pgApprovedAt) {
        LocalDateTime now = now();
        payment.approve(pgApprovedAt, now);

        if (paymentMapper.approve(payment) == 0) {
            // 같은 결제의 다른 요청이 먼저 승인했다 → 그 결과를 돌려준다 (멱등)
            Payment latest = paymentMapper.findById(payment.getPaymentId()).orElseThrow();
            if (latest.getStatus() == PaymentStatus.APPROVED) {
                return latest;
            }
            // Toss는 승인했는데 우리는 다른 상태(FAILED 등). 돈과 기록이 어긋났다 → 대사(#12)가 "PG에만 있음"으로 잡는다
            throw new IllegalStateException("Toss 승인됐는데 결제가 대기 상태가 아님: orderNo=" + payment.getOrderNo()
                    + ", status=" + latest.getStatus());
        }

        int paid = sellerOrderMapper.markPaidByPaymentId(payment.getPaymentId(), now);
        if (paid == 0) {
            // 결제 하나에는 판매자별 주문이 최소 하나 있다 (9-3). 0이면 데이터가 깨진 것 → 전부 되돌린다
            throw new IllegalStateException("결제 전 판매자별 주문이 없음: orderNo=" + payment.getOrderNo());
        }
        int removed = cartItemMapper.deleteOrderedItems(payment.getMemberId(), payment.getPaymentId());
        log.info("결제 승인: orderNo={}, 판매자별 주문 {}건, 장바구니 {}줄 비움", payment.getOrderNo(), paid, removed);
        return payment;
    }

    /**
     * T-03 + T-12 (api.md 4.8 6단계 "명확한 실패").
     * 0행 = 다른 요청이 먼저 상태를 바꿨다 (드물다). 판매자별 주문은 건드리지 않는다.
     */
    @Transactional
    public void fail(Payment payment, String failureCode) {
        LocalDateTime now = now();
        payment.fail(failureCode, now);
        if (paymentMapper.fail(payment) == 0) {
            log.warn("결제 실패 처리 건너뜀(이미 다른 상태): orderNo={}", payment.getOrderNo());
            return;
        }
        sellerOrderMapper.cancelByPaymentId(payment.getPaymentId(), now);
        log.info("결제 실패: orderNo={}, code={}", payment.getOrderNo(), payment.getFailureCode());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}