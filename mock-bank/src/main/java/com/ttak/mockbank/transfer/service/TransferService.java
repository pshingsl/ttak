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
            // 같은 키가 동시에 두 번 온 경우: 먼저 저장된 결과를 돌려준다.
            // [잠금 읽기를 쓰는 이유] 이 트랜잭션은 맨 위 조회에서 "기록 없음"을 이미 읽었다. MySQL 기본(REPEATABLE READ)에서는
            // 보통 읽기가 그 시점의 값을 다시 보여줘서, 방금 커밋된 다른 요청의 기록이 보이지 않는다 → 빈 값 → 500 (#12 12-6에서 발견)
            Transfer first = transferMapper.findLatestByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException("멱등 키 중복인데 기록이 없음: key=" + idempotencyKey));
            return new Handled(Optional.of(first), false, false);          // ← catch 안: 먼저 저장된 결과(first)
        }
        return new Handled(Optional.of(transfer), false, outcome == TransferOutcome.SUCCEED_WITHOUT_RESPONSE);   // ← catch 밖: 내가 저장한 결과
    }   // ← transfer 메서드 끝

    /** 결과 조회 (POL-20의 응답 없음 후 조회). 없으면 빈 값 → 404 */
    @Transactional(readOnly = true)
    public Optional<Transfer> find(String idempotencyKey) {
        return transferMapper.findByIdempotencyKey(idempotencyKey);
    }
}