package com.ttak.order.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.money.Money;
import com.ttak.order.client.PgClient;
import com.ttak.order.client.PgNoResponseException;
import com.ttak.order.client.PgRejectedException;
import com.ttak.order.domain.OrderNo;
import com.ttak.order.domain.Payment;
import com.ttak.order.domain.PgPayment;
import com.ttak.order.domain.PgPaymentStatus;
import com.ttak.order.dto.PaymentConfirmRequest;
import com.ttak.order.dto.PaymentConfirmResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * 결제 승인 흐름 (FR-ORD-04, 05, 06, 07, POL-30, POL-39, S-01, api.md 4.8).
 *
 * [@Transactional을 붙이지 않는다] ← 이 클래스에서 가장 중요한 규칙
 * Toss 호출을 트랜잭션 밖에서 하기 위해서다 (POL-30). DB는 PaymentStateService의 짧은 트랜잭션들이 바꾼다.
 * 여기에 @Transactional을 붙이면 (1) Toss를 기다리는 동안 DB 커넥션을 잡고,
 * (2) 실패 기록(fail) 뒤에 던지는 502가 그 기록까지 되돌린다. PaymentConfirmCommitTest가 (2)를 잡는다.
 */
@Service
@RequiredArgsConstructor
public class PaymentConfirmService {

    private static final Logger log = LoggerFactory.getLogger(PaymentConfirmService.class);

    /** 우리가 정한 실패 코드. Toss 코드와 구분되게 TTAK_로 시작한다 (payment.failure_code) */
    static final String LOOKUP_MISMATCH = "TTAK_LOOKUP_MISMATCH";
    static final String PG_PAYMENT_NOT_FOUND = "TTAK_PG_PAYMENT_NOT_FOUND";

    private final PaymentStateService state;
    private final PgClient pgClient;

    public PaymentConfirmResponse confirm(long memberId, PaymentConfirmRequest request) {
        OrderNo orderNo = new OrderNo(request.orderNo());
        Payment payment = state.findMine(memberId, orderNo);   // 1. 없거나 남의 것 → 404

        // 2~4. 무엇을 할지는 도메인이 정한다 (멱등, 금액, 키 비교)
        return switch (payment.decideConfirm(request.paymentKey(), Money.of(request.amount()))) {
            case ALREADY_APPROVED -> PaymentConfirmResponse.from(payment);
            case LOOKUP_FIRST -> lookupThenApprove(payment, orderNo);
            case REQUEST_APPROVAL -> requestApproval(state.attachPaymentKey(payment, request.paymentKey()), orderNo);
        };
    }

    /**
     * 주문 내역의 "결제 확인" (FR-ORD-10, POL-39, api.md 4.8-3, 2026-12-25 결정).
     * 결제 결과 화면을 떠난 구매자가 결과 모름 결제를 스스로 확인한다. 요청 값 없이 **저장된 키·금액**으로
     * 승인 요청의 4단계(Toss 조회부터)와 같은 길을 간다. 그래서 돈이 두 번 나가지 않는다 (조회로 먼저 확인)
     * 트랜잭션을 붙이지 않는다: Toss 호출은 트랜잭션 밖 (state의 짧은 트랜잭션들만 쓴다)
     */
    public PaymentConfirmResponse recheck(long memberId, long paymentId) {
        Payment payment = state.findMineById(memberId, paymentId);   // 없거나 남의 것 → 404
        return switch (payment.decideRecheck()) {
            case ALREADY_APPROVED -> PaymentConfirmResponse.from(payment);
            case LOOKUP_FIRST -> lookupThenApprove(payment, new OrderNo(payment.getOrderNo()));
            // decideRecheck는 이 값을 돌려주지 않는다 (키가 없으면 409). 생기면 규칙이 바뀐 것
            case REQUEST_APPROVAL -> throw new IllegalStateException("다시 확인에서 처음 승인 요청: paymentId=" + paymentId);
        };
    }

    /** 6. [트랜잭션 밖] Toss 승인 → 7. 결과에 따라 저장 */
    private PaymentConfirmResponse requestApproval(Payment payment, OrderNo orderNo) {
        PgPayment result;
        try {
            result = pgClient.confirm(payment.getPgPaymentKey(), orderNo, payment.getTotalAmount());
        } catch (PgRejectedException e) {
            state.fail(payment, e.getCode());   // 커밋된 뒤에 아래 예외가 나간다
            throw new BusinessException(ErrorCode.PG_APPROVAL_FAILED, "orderNo=" + orderNo.value());
        } catch (PgNoResponseException e) {
            // 결과를 모른다: 아무것도 바꾸지 않는다. READY + 키 저장됨 → 다시 요청이 오면 조회부터 (POL-39)
            throw new BusinessException(ErrorCode.PG_TIMEOUT, "orderNo=" + orderNo.value());
        }

        if (!result.isApprovedFor(orderNo, payment.getTotalAmount())) {
            // 우리가 보낸 주문번호·금액과 다른 승인 응답. 생기면 안 되는 일이라 실패로 단정하지 않는다:
            // 실패로 바꿨는데 실제로는 돈이 나갔으면 되돌릴 방법이 없다. 대기(결과 모름)로 둔다:
            // 구매자 주문 내역에 "결제 확인 중"으로 보이고 다시 확인할 수 있다 (4.8-3). 결제 대사는 P2(FR-REC-01)
            log.error("Toss 승인 응답이 요청과 다름: orderNo={}, 응답={}", orderNo.value(), result);
            throw new BusinessException(ErrorCode.PG_TIMEOUT, "승인 응답 불일치: orderNo=" + orderNo.value());
        }
        return PaymentConfirmResponse.from(state.approve(payment, result.approvedAt()));
    }

    /** 4. 전에 승인을 요청한 결제: [트랜잭션 밖] Toss 조회로 실제 상태를 먼저 본다 (POL-39 3번, S-01) */
    private PaymentConfirmResponse lookupThenApprove(Payment payment, OrderNo orderNo) {
        Optional<PgPayment> found;
        try {
            found = pgClient.findPayment(payment.getPgPaymentKey());
        } catch (PgNoResponseException | PgRejectedException e) {
            // 조회가 안 되면 판단할 근거가 없다 → 그대로 두고 "확인 중"
            throw new BusinessException(ErrorCode.PG_TIMEOUT, "조회 실패: orderNo=" + orderNo.value());
        }

        Money amount = payment.getTotalAmount();
        if (found.isPresent() && found.get().isApprovedFor(orderNo, amount)) {
            // 이미 승인돼 있다: Toss 승인을 다시 부르지 않고 우리 쪽만 저장
            return PaymentConfirmResponse.from(state.approve(payment, found.get().approvedAt()));
        }
        if (found.isPresent() && found.get().status() == PgPaymentStatus.PENDING && found.get().matches(orderNo, amount)) {
            // 승인 전이다: 이제 승인을 요청한다 (키는 이미 저장돼 있다)
            return requestApproval(payment, orderNo);
        }

        // 없음, 취소·만료, 또는 주문번호·금액이 우리와 다름 (S-01: 조회 결과를 그대로 믿지 않는다)
        String code = found.isEmpty() ? PG_PAYMENT_NOT_FOUND : LOOKUP_MISMATCH;
        log.warn("Toss 조회 결과로 실패 처리: orderNo={}, 조회={}", orderNo.value(), found.map(PgPayment::toString).orElse("없음"));
        state.fail(payment, code);
        throw new BusinessException(ErrorCode.PG_APPROVAL_FAILED, "orderNo=" + orderNo.value());
    }
}
