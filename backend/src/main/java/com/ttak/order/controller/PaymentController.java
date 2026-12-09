package com.ttak.order.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.security.AuthUser;
import com.ttak.order.dto.PaymentConfirmRequest;
import com.ttak.order.dto.PaymentConfirmResponse;
import com.ttak.order.service.PaymentConfirmService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 결제 API (api.md 3.4, 4.8). /api/** 라서 회원만 (SecurityConfig) */
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentConfirmService paymentConfirmService;

    /** 결제 승인. 새로 만드는 것이 아니라 상태를 바꾸는 것이라 200 (이미 승인된 결제를 다시 보내도 200) */
    @PostMapping("/confirm")
    public ApiResponse<PaymentConfirmResponse> confirm(@AuthenticationPrincipal AuthUser user,
                                                       @Valid @RequestBody PaymentConfirmRequest request) {
        return ApiResponse.ok(paymentConfirmService.confirm(user.id(), request));
    }
}