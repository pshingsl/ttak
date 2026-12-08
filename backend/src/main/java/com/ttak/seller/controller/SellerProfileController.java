package com.ttak.seller.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.seller.dto.SellerProfileResponse;
import com.ttak.seller.service.SellerProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 판매자 API (api.md 3.2). /api/seller/** 라서 SellerAccessInterceptor가 먼저 승인 여부를 확인한다.
 * 그래서 이 클래스에는 권한 확인 코드가 없다. @CurrentSeller로 확인된 sellerId만 받는다.
 */
@RestController
@RequestMapping("/api/seller")
@RequiredArgsConstructor
public class SellerProfileController {

    private final SellerProfileService sellerProfileService;

    /** 판매자 정보 (api.md 4.3-2) */
    @GetMapping("/profile")
    public ApiResponse<SellerProfileResponse> profile(@CurrentSeller long sellerId) {
        return ApiResponse.ok(sellerProfileService.getProfile(sellerId));
    }
}