package com.ttak.mockbank.transfer.service;

import com.ttak.mockbank.transfer.domain.Transfer;
import com.ttak.mockbank.transfer.domain.TransferOutcome;
import com.ttak.mockbank.transfer.dto.TransferRequest;
import com.ttak.mockbank.transfer.mapper.TransferMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * 송금 받기와 결과 조회 (POL-19, POL-20).
 *  - 같은 멱등 키가 다시 오면 처음 결과를 그대로 돌려준다 (새로 처리하지 않음)
 *  - 점검 중(777)은 기록하지 않는다. 은행이 요청을 받지 않은 것이라, 같은 키로 조회하면 "기록 없음"
 */
@Service
@RequiredArgsConstructor
public class TransferService {

    private final TransferMapper transferMapper;
    private final Clock clock;

    /** 송금 처리 결과. delayResponse면 컨트롤러가 응답을 늦게 보낸다 (888, 트랜잭션은 이미 끝난 뒤) */
    public record Handled(Optional<Transfer> transfer, boolean maintenance, boolean delayResponse) {
    }

    @Transactional
    public Handled transfer(String idempotencyKey, TransferRequest request) {
        Optional<Transfer> existing = transferMapper.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return new Handled(existing, false, false);
        }

        TransferOutcome outcome = TransferOutcome.of(request.accountNumber());
        if (outcome == TransferOutcome.MAINTENANCE) {
            return new Handled(Optional.empty(), true, false);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        Transfer transfer = outcome == TransferOutcome.FAIL
                ? Transfer.failed(idempotencyKey, request.bankCode(), request.accountNumber(), request.amount(),
                Transfer.INVALID_ACCOUNT, now)
                : Transfer.succeeded(idempotencyKey, request.bankCode(), request.accountNumber(), request.amount(),
                "MB-" + UUID.randomUUID(), now);
        try {
            transferMapper.insert(transfer);
        } catch (DuplicateKeyException e) {
            // 같은 키가 동시에 두 번 온 경우: 먼저 저장된 결과를 돌려준다
            return new Handled(transferMapper.findByIdempotencyKey(idempotencyKey), false, false);
        }
        return new Handled(Optional.of(transfer), false, outcome == TransferOutcome.SUCCEED_WITHOUT_RESPONSE);
    }

    /** 결과 조회 (POL-20의 응답 없음 후 조회). 없으면 빈 값 → 404 */
    @Transactional(readOnly = true)
    public Optional<Transfer> find(String idempotencyKey) {
        return transferMapper.findByIdempotencyKey(idempotencyKey);
    }
}