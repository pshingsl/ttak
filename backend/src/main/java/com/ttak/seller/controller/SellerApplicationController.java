package com.ttak.seller.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.security.AuthUser;
import com.ttak.seller.dto.MySellerApplicationResponse;
import com.ttak.seller.dto.SellerApplicationRequest;
import com.ttak.seller.dto.SellerApplicationResponse;
import com.ttak.seller.service.SellerApplicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 판매자 신청 API (api.md 3.2, 4.3).
 *
 * URL이 /api/seller/...가 아닌 이유 (api.md 3.2):
 * 신청은 "아직 판매자가 아닌 회원"이 한다. /api/seller/**는 7-5에서 "승인된 판매자만"으로 막을 경로다.
 * 여기는 SecurityConfig의 /api/** → MEMBER 규칙만 걸린다 (로그인한 회원이면 누구나).
 */
@RestController
@RequestMapping("/api/seller-applications")
@RequiredArgsConstructor
public class SellerApplicationController {

    private final SellerApplicationService sellerApplicationService;

    /** 판매자 신청·재신청 (api.md 4.3). 성공하면 201 Created */
    @PostMapping
    public ResponseEntity<ApiResponse<SellerApplicationResponse>> apply(
            @AuthenticationPrincipal AuthUser user,
            @Valid @RequestBody SellerApplicationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(sellerApplicationService.apply(user.id(), request)));
    }

    /** 내 신청 상태 (api.md 4.3-1) */
    @GetMapping("/me")
    public ApiResponse<MySellerApplicationResponse> myApplication(@AuthenticationPrincipal AuthUser user) {
        return ApiResponse.ok(sellerApplicationService.getMyApplication(user.id()));
    }
}