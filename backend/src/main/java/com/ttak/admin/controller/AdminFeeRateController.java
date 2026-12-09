package com.ttak.admin.controller;

import com.ttak.admin.dto.FeeRateRegisterRequest;
import com.ttak.admin.dto.FeeRateResponse;
import com.ttak.admin.service.FeeRateAdminService;
import com.ttak.common.response.ApiResponse;
import com.ttak.common.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 관리자 수수료율 (api.md 3.8, 4.15). /api/admin/** 라서 관리자만 (SecurityConfig hasRole("ADMIN")).
 * admin.id()는 admin_id다 (관리자 토큰).
 */
@RestController
@RequestMapping("/api/admin/fee-rates")
@RequiredArgsConstructor
public class AdminFeeRateController {

    private final FeeRateAdminService feeRateAdminService;

    /** 등록. 새 요율 행이 생겨서 201 */
    @PostMapping
    public ResponseEntity<ApiResponse<FeeRateResponse>> register(@AuthenticationPrincipal AuthUser admin,
                                                                 @Valid @RequestBody FeeRateRegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(feeRateAdminService.register(admin.id(), request)));
    }

    /** 이력. categoryId가 없으면 전체 카테고리 */
    @GetMapping
    public ApiResponse<List<FeeRateResponse>> history(@RequestParam(required = false) Long categoryId) {
        return ApiResponse.ok(feeRateAdminService.getHistory(categoryId));
    }
}