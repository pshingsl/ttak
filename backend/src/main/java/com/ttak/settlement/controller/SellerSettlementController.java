package com.ttak.settlement.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.response.PageResponse;
import com.ttak.seller.controller.CurrentSeller;
import com.ttak.settlement.domain.SettlementSearchRange;
import com.ttak.settlement.domain.SettlementStatus;
import com.ttak.settlement.dto.SettlementDetailResponse;
import com.ttak.settlement.dto.SettlementResponse;
import com.ttak.settlement.dto.SettlementSummaryResponse;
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
 * 판매자 정산 API (api.md 3.7, FR-STL-10). /api/seller/** 라서 승인된 판매자만 (SellerAccessInterceptor).
 * 요약의 주소가 /settlements 아래가 아니라서(/settlement-summary) 공통 주소는 /api/seller까지만 둔다.
 */
@RestController
@RequestMapping("/api/seller")
@RequiredArgsConstructor
public class SellerSettlementController {

    private final SettlementQueryService settlementQueryService;

    /** 정산 요약 (api.md 4.12) */
    @GetMapping("/settlement-summary")
    public ApiResponse<SettlementSummaryResponse> summary(@CurrentSeller long sellerId) {
        return ApiResponse.ok(settlementQueryService.getSummary(sellerId));
    }

    /**
     * 정산 내역 (api.md 4.13). from·to는 정산 기간 시작일 기준 [from, to), 둘 다 없으면 전체 (11-3 결정).
     * 날짜 형식은 2026-11-01. 형식이 틀리거나 없는 상태 이름이면 GlobalExceptionHandler가 400으로 바꾼다
     */
    @GetMapping("/settlements")
    public ApiResponse<PageResponse<SettlementResponse>> settlements(
            @CurrentSeller long sellerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) SettlementStatus status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "0 이상이어야 합니다") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "1 이상이어야 합니다")
            @Max(value = 100, message = "100 이하여야 합니다") int size) {
        return ApiResponse.ok(settlementQueryService.getMySettlements(sellerId, status,
                SettlementSearchRange.of(from, to), page, size));
    }

    /** 정산 상세 (api.md 4.14). 없거나 내 정산이 아니면 404 */
    @GetMapping("/settlements/{settlementId}")
    public ApiResponse<SettlementDetailResponse> settlement(@CurrentSeller long sellerId,
                                                            @PathVariable long settlementId) {
        return ApiResponse.ok(settlementQueryService.getMySettlement(sellerId, settlementId));
    }
}