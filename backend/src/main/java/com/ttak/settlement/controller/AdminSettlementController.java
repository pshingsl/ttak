package com.ttak.settlement.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.response.PageResponse;
import com.ttak.settlement.domain.SettlementSearchRange;
import com.ttak.settlement.domain.SettlementStatus;
import com.ttak.settlement.dto.AdminSettlementDetailResponse;
import com.ttak.settlement.dto.AdminSettlementResponse;
import com.ttak.settlement.service.SettlementQueryService;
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
 * 관리자 정산 API (api.md 3.8, 4.16, FR-STL-10). /api/admin/** 라서 관리자만 (SecurityConfig).
 * 조건은 판매자 API와 같고 sellerId로 판매자를 고를 수 있다 (없으면 전체).
 */
@RestController
@RequestMapping("/api/admin/settlements")
@RequiredArgsConstructor
public class AdminSettlementController {

    private final SettlementQueryService settlementQueryService;

    @GetMapping
    public ApiResponse<PageResponse<AdminSettlementResponse>> settlements(
            @RequestParam(required = false) Long sellerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) SettlementStatus status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "0 이상이어야 합니다") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "1 이상이어야 합니다")
            @Max(value = 100, message = "100 이하여야 합니다") int size) {
        return ApiResponse.ok(settlementQueryService.getSettlements(sellerId, status,
                SettlementSearchRange.of(from, to), page, size));
    }

    /** 정산 상세. 계좌는 은행 코드·예금주만 (11-3 결정) */
    @GetMapping("/{settlementId}")
    public ApiResponse<AdminSettlementDetailResponse> settlement(@PathVariable long settlementId) {
        return ApiResponse.ok(settlementQueryService.getSettlement(settlementId));
    }
}