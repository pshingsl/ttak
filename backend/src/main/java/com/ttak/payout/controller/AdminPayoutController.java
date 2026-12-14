package com.ttak.payout.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.response.PageResponse;
import com.ttak.payout.domain.PayoutSearchRange;
import com.ttak.payout.domain.PayoutStatus;
import com.ttak.payout.dto.AdminPayoutDetailResponse;
import com.ttak.payout.dto.AdminPayoutResponse;
import com.ttak.payout.service.PayoutQueryService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 관리자 지급 API (api.md 3.8, 4.16, FR-PAY-01~03, UI-A-06). /api/admin/** 라서 관리자만 (SecurityConfig).
 * 목록 조건: sellerId, status, 지급일 [from, to). 모두 선택. 관리자 확인 대기 처리(재시도)는 P2 (FR-PAY-04)
 */
@RestController
@RequestMapping("/api/admin/payouts")
@RequiredArgsConstructor
public class AdminPayoutController {

    private final PayoutQueryService payoutQueryService;

    @GetMapping
    public ApiResponse<PageResponse<AdminPayoutResponse>> payouts(
            @RequestParam(required = false) Long sellerId,
            @RequestParam(required = false) PayoutStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "0 이상이어야 합니다") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "1 이상이어야 합니다")
            @Max(value = 100, message = "100 이하여야 합니다") int size) {
        return ApiResponse.ok(payoutQueryService.getPayouts(sellerId, status, PayoutSearchRange.of(from, to), page, size));
    }

    /** 지급 상세 (보낸 계좌는 가린 값, 시도 이력 포함) */
    @GetMapping("/{payoutId}")
    public ApiResponse<AdminPayoutDetailResponse> payout(@PathVariable long payoutId) {
        return ApiResponse.ok(payoutQueryService.getPayout(payoutId));
    }
}