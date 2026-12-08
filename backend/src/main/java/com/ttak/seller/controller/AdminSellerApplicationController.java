package com.ttak.seller.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.response.PageResponse;
import com.ttak.common.security.AuthUser;
import com.ttak.seller.domain.SellerStatus;
import com.ttak.seller.dto.AdminSellerApplicationItem;
import com.ttak.seller.dto.SellerRejectRequest;
import com.ttak.seller.dto.SellerReviewResponse;
import com.ttak.seller.service.SellerReviewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자: 판매자 신청 처리 (api.md 3.8, 4.4, 4.4-1).
 *
 * seller 패키지에 둔 이유: 다루는 것이 판매자라서 (기능별 패키지, conventions.md 1장).
 * 관리자만 쓸 수 있는 건 URL(/api/admin/**)과 SecurityConfig의 hasRole("ADMIN")이 정한다.
 *
 * @AuthenticationPrincipal AuthUser admin: 관리자 토큰이라 admin.id()는 admin_id다 (6-5c AdminAuthService).
 */
@RestController
@RequestMapping("/api/admin/seller-applications")
@RequiredArgsConstructor
public class AdminSellerApplicationController {

    private final SellerReviewService sellerReviewService;

    /**
     * 신청 목록 (api.md 4.4-1). 기본은 승인 대기, 오래된 순.
     * @Min, @Max를 파라미터에 바로 붙이면 Spring이 검사하고, 어기면 HandlerMethodValidationException → 400 INVALID_INPUT.
     * status에 없는 값(예: ABC)을 보내면 Enum으로 바꾸지 못해 400이다.
     */
    @GetMapping
    public ApiResponse<PageResponse<AdminSellerApplicationItem>> applications(
            @RequestParam(defaultValue = "PENDING") SellerStatus status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "0 이상이어야 합니다") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "1 이상이어야 합니다")
            @Max(value = 100, message = "100 이하여야 합니다") int size) {
        return ApiResponse.ok(sellerReviewService.getApplications(status, page, size));
    }

    /** 승인 (api.md 4.4). 요청 본문 없음 */
    @PostMapping("/{sellerId}/approve")
    public ApiResponse<SellerReviewResponse> approve(@AuthenticationPrincipal AuthUser admin,
                                                     @PathVariable long sellerId) {
        return ApiResponse.ok(sellerReviewService.approve(admin.id(), sellerId));
    }

    /** 반려 (api.md 4.4). 사유 필수 */
    @PostMapping("/{sellerId}/reject")
    public ApiResponse<SellerReviewResponse> reject(@AuthenticationPrincipal AuthUser admin,
                                                    @PathVariable long sellerId,
                                                    @Valid @RequestBody SellerRejectRequest request) {
        return ApiResponse.ok(sellerReviewService.reject(admin.id(), sellerId, request.reason()));
    }
}