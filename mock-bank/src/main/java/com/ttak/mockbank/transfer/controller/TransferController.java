package com.ttak.mockbank.transfer.controller;

import com.ttak.mockbank.config.MockBankProperties;
import com.ttak.mockbank.transfer.domain.Transfer;
import com.ttak.mockbank.transfer.domain.TransferResult;
import com.ttak.mockbank.transfer.dto.TransferRequest;
import com.ttak.mockbank.transfer.dto.TransferResponse;
import com.ttak.mockbank.transfer.service.TransferService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 모의 은행 API (api.md 3.10).
 *  POST /mock-bank/transfers                    송금. 헤더 Idempotency-Key 필수
 *  GET  /mock-bank/transfers/{idempotencyKey}   결과 조회. 기록이 없으면 404
 */
@RestController
@RequestMapping("/mock-bank/transfers")
@RequiredArgsConstructor
public class TransferController {

    private final TransferService transferService;
    private final MockBankProperties properties;

    @PostMapping
    public ResponseEntity<TransferResponse> transfer(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 50) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) throws InterruptedException {
        TransferService.Handled handled = transferService.transfer(idempotencyKey, request);
        if (handled.maintenance()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(TransferResponse.maintenance());
        }
        if (handled.delayResponse()) {
            // 888: 송금은 이미 성공으로 기록(커밋)됐다. 응답만 정산 서버의 제한 시간보다 늦게 보낸다
            Thread.sleep(properties.noResponseDelay().toMillis());
        }
        return toResponse(handled.transfer().orElseThrow());
    }

    @GetMapping("/{idempotencyKey}")
    public ResponseEntity<TransferResponse> find(@PathVariable String idempotencyKey) {
        return transferService.find(idempotencyKey)
                .map(TransferController::toResponse)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(TransferResponse.notFound()));
    }

    /** 성공 200, 실패 400 (api.md 3.10) */
    private static ResponseEntity<TransferResponse> toResponse(Transfer transfer) {
        if (transfer.getResult() == TransferResult.SUCCEEDED) {
            return ResponseEntity.ok(TransferResponse.succeeded(transfer.getBankTransactionId()));
        }
        return ResponseEntity.badRequest().body(TransferResponse.failed(transfer.getResponseCode()));
    }
}