package com.ttak.payout.service;

import com.ttak.common.crypto.AccountNumberCipher;
import com.ttak.payout.client.BankClient;
import com.ttak.payout.client.BankResult;
import com.ttak.payout.client.BankTransferRequest;
import com.ttak.payout.domain.PayoutStatus;
import com.ttak.seller.domain.AccountNumber;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 지급 하나를 이번 실행에서 처리한다 (FR-PAY-01 ~ 03, POL-20). 지급 배치(12-4)가 지급마다 부른다.
 *
 * 이 클래스에는 @Transactional이 없다. 순서:
 *   1. PayoutAttemptService.prepare  (트랜잭션 1: 판단, 보낼 거면 시도 저장 → 커밋)
 *   2. 은행 호출                       (트랜잭션 밖, POL-30: 은행이 느려도 DB 커넥션을 잡지 않음)
 *   3. PayoutAttemptService.record   (트랜잭션 2: 결과 기록, 지급·정산 상태)
 * 2와 3 사이에 앱이 죽으면 시도는 REQUESTED로 남고, 다음 실행이 일정 시간 뒤 은행에 조회한다 (보내지 않음).
 */
@Service
@RequiredArgsConstructor
public class PayoutProcessService {

    private static final Logger log = LoggerFactory.getLogger(PayoutProcessService.class);

    /** 이번 처리 뒤 지급 상태. SKIPPED는 이번 실행에서 손대지 않음 */
    public enum Result { PAID, WAITING_ADMIN, IN_PROGRESS, SKIPPED }

    private final PayoutAttemptService attemptService;
    private final BankClient bankClient;
    private final AccountNumberCipher accountNumberCipher;

    public Result process(long payoutId) {
        PayoutAttemptService.Step step = attemptService.prepare(payoutId);
        return switch (step) {
            case PayoutAttemptService.Finished finished -> toResult(finished.status());
            case PayoutAttemptService.Skip skip -> {
                log.info("지급 건너뜀 payoutId={} ({})", payoutId, skip.reason());
                yield Result.SKIPPED;
            }
            case PayoutAttemptService.Send send -> {
                BankResult result = bankClient.transfer(toRequest(send));
                yield toResult(attemptService.record(payoutId, send.attemptId(), result));
            }
            case PayoutAttemptService.LookUp lookUp -> {
                BankResult result = bankClient.lookUp(lookUp.idempotencyKey());
                yield toResult(attemptService.record(payoutId, lookUp.attemptId(), result));
            }
        };
    }

    /** 보내기 직전에만 복호화한다 (POL-37). 원문은 AccountNumber에 담아 로그에 찍혀도 가려지게 */
    private BankTransferRequest toRequest(PayoutAttemptService.Send send) {
        AccountNumber accountNumber = new AccountNumber(accountNumberCipher.decrypt(send.account().accountNumberEnc()));
        return new BankTransferRequest(send.idempotencyKey(), send.account().bankCode(), accountNumber,
                send.account().accountHolder(), send.amount());
    }

    private static Result toResult(PayoutStatus status) {
        return switch (status) {
            case PAID -> Result.PAID;
            case WAITING_ADMIN -> Result.WAITING_ADMIN;
            case IN_PROGRESS -> Result.IN_PROGRESS;
            default -> throw new IllegalStateException("처리 뒤 지급 상태가 예상 밖: " + status);
        };
    }
}