package com.ttak.payout.service;

import com.ttak.common.config.TtakPolicyProperties;
import com.ttak.common.money.Money;
import com.ttak.payout.client.BankProperties;
import com.ttak.payout.client.BankResult;
import com.ttak.payout.domain.Payout;
import com.ttak.payout.domain.PayoutAttempt;
import com.ttak.payout.domain.PayoutAttemptStatus;
import com.ttak.payout.domain.PayoutPlan;
import com.ttak.payout.domain.PayoutStatus;
import com.ttak.payout.mapper.PayoutAttemptMapper;
import com.ttak.payout.mapper.PayoutMapper;
import com.ttak.settlement.dto.SettlementPayoutAccount;
import com.ttak.settlement.service.SettlementPayoutService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 지급 하나의 DB 쪽 일 (POL-20, state-machines.md 6·7장). 트랜잭션 두 개로 나뉜다.
 * 은행 호출은 이 두 트랜잭션 사이, 트랜잭션 밖에서 PayoutProcessService가 한다 (POL-30, conventions.md 17장).
 *
 *   prepare  : 지급을 잠그고 → 이번에 할 일을 정하고(PayoutPlan) → 보낼 거면 시도를 REQUESTED로 저장 → 커밋
 *   (은행 호출)
 *   record   : 지급을 다시 잠그고 → 시도에 결과를 기록 → 성공이면 지급·정산 완료, 실패가 최대면 관리자 확인 대기 → 커밋
 *
 * 시도를 먼저 커밋하는 이유: 은행 호출 중에 앱이 죽어도 "보냈을 수 있는 시도"가 남아, 다음 실행이 다시 보내지 않고 조회한다.
 */
@Service
@RequiredArgsConstructor
public class PayoutAttemptService {

    private final PayoutMapper payoutMapper;
    private final PayoutAttemptMapper attemptMapper;
    private final SettlementPayoutService settlementPayoutService;   // 다른 기능은 서비스로 (CLAUDE.md)
    private final TtakPolicyProperties policy;
    private final BankProperties bankProperties;
    private final Clock clock;

    /** prepare의 결과: 이번에 할 일 */
    public sealed interface Step permits Finished, Skip, Send, LookUp {
    }

    /** 은행을 부르지 않고 끝남 (지급 완료 또는 관리자 확인 대기로 바꿈) */
    public record Finished(PayoutStatus status) implements Step {
    }

    /** 이번 실행에서는 손대지 않음 (이미 끝난 지급, 다른 실행이 보내는 중) */
    public record Skip(String reason) implements Step {
    }

    /** 새 시도를 저장했다. 이 계좌로 송금한다 */
    public record Send(long attemptId, String idempotencyKey, SettlementPayoutAccount account, Money amount)
            implements Step {
    }

    /** 결과를 모르는 시도가 있다. 은행에 조회한다 */
    public record LookUp(long attemptId, String idempotencyKey) implements Step {
    }

    @Transactional
    public Step prepare(long payoutId) {
        LocalDateTime now = LocalDateTime.now(clock);
        Payout payout = lock(payoutId);
        if (payout.getStatus() != PayoutStatus.READY && payout.getStatus() != PayoutStatus.IN_PROGRESS) {
            return new Skip("status=" + payout.getStatus());
        }
        List<PayoutAttempt> attempts = attemptMapper.findByPayoutId(payoutId);
        PayoutPlan plan = plan(attempts, now);

        return switch (plan.action()) {
            case SUCCEEDED -> {
                // 앞 실행이 은행 성공을 기록했는데 지급 완료를 못 한 경우 (보통은 record에서 함께 끝남)
                markPaid(payout, now);
                yield new Finished(PayoutStatus.PAID);
            }
            case GIVE_UP -> {
                giveUp(payout, now);
                yield new Finished(PayoutStatus.WAITING_ADMIN);
            }
            case WAIT -> new Skip("요청 중인 시도가 있음 (다른 실행이 보내는 중일 수 있음)");
            case LOOK_UP -> new LookUp(plan.attemptToLookUp().getPayoutAttemptId(), plan.attemptToLookUp().getIdempotencyKey());
            case SEND -> {
                start(payout, now);
                PayoutAttempt attempt = PayoutAttempt.request(payoutId, plan.newAttemptNo(), now);
                attemptMapper.insert(attempt);
                SettlementPayoutAccount account = settlementPayoutService.getFixedAccount(payout.getSettlementId());
                yield new Send(attempt.getPayoutAttemptId(), attempt.getIdempotencyKey(), account, payout.getAmount());
            }
        };
    }

    /**
     * 은행 결과를 시도에 기록하고, 지급 상태를 따라 바꾼다.
     * @return 기록 뒤 지급 상태 (PAID, WAITING_ADMIN, IN_PROGRESS)
     */
    @Transactional
    public PayoutStatus record(long payoutId, long attemptId, BankResult result) {
        LocalDateTime now = LocalDateTime.now(clock);
        Payout payout = lock(payoutId);
        List<PayoutAttempt> attempts = attemptMapper.findByPayoutId(payoutId);
        PayoutAttempt attempt = attempts.stream()
                .filter(a -> a.getPayoutAttemptId() == attemptId)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("지급의 시도가 아닙니다: payoutId=" + payoutId + ", attemptId=" + attemptId));
        PayoutAttemptStatus before = attempt.getStatus();

        switch (result.outcome()) {
            case SUCCEEDED -> attempt.succeed(result.bankTransactionId(), now);
            case FAILED -> attempt.fail(result.code(), now);
            case DEFERRED -> attempt.defer(result.code(), now);
            case UNKNOWN -> {
                if (before != PayoutAttemptStatus.REQUESTED) {
                    return payout.getStatus();   // 조회도 결과를 모름: 그대로 두고 다음 실행에서 다시 조회
                }
                attempt.markUnknown();
            }
        }
        if (attemptMapper.updateResult(attempt, before) == 0) {
            throw new IllegalStateException("잠근 지급의 시도 결과 UPDATE가 0행: key=" + attempt.getIdempotencyKey());
        }

        if (attempt.getStatus() == PayoutAttemptStatus.SUCCEEDED) {
            markPaid(payout, now);
        } else if (attempt.getStatus() == PayoutAttemptStatus.FAILED
                && plan(attempts, now).action() == PayoutPlan.Action.GIVE_UP) {
            giveUp(payout, now);
        }
        // 점검 중·응답 없음·실패(횟수 남음)는 지급을 IN_PROGRESS로 두고 다음 실행에서 이어서 처리 (지급 하나에 실행마다 호출 한 번)
        return payout.getStatus();
    }

    // =================================================================

    private Payout lock(long payoutId) {
        return payoutMapper.findForUpdate(payoutId)
                .orElseThrow(() -> new IllegalStateException("지급이 없습니다: payoutId=" + payoutId));
    }

    private PayoutPlan plan(List<PayoutAttempt> attempts, LocalDateTime now) {
        return PayoutPlan.of(attempts, policy.payoutMaxAttempts(), now.minus(bankProperties.staleRequestAfter()));
    }

    /** T-51. 이미 IN_PROGRESS면 그대로 */
    private void start(Payout payout, LocalDateTime now) {
        PayoutStatus before = payout.getStatus();
        payout.start(now);
        if (before != payout.getStatus()) {
            update(payout, before);
        }
    }

    /** T-53 + T-44: 지급 완료와 정산 완료를 같은 트랜잭션에서 */
    private void markPaid(Payout payout, LocalDateTime now) {
        payout.markPaid(now, now);
        update(payout, PayoutStatus.IN_PROGRESS);
        settlementPayoutService.markPaid(payout.getSettlementId());
    }

    /** T-54. 정산은 CONFIRMED로 둔다 (state-machines.md 5장) */
    private void giveUp(Payout payout, LocalDateTime now) {
        payout.waitForAdmin(now);
        update(payout, PayoutStatus.IN_PROGRESS);
    }

    private void update(Payout payout, PayoutStatus expected) {
        if (payoutMapper.updateStatus(payout, expected) == 0) {
            throw new IllegalStateException("잠근 지급의 상태 UPDATE가 0행: payoutId=" + payout.getPayoutId());
        }
    }
}