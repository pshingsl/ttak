package com.ttak.order.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.security.AuthUser;
import com.ttak.order.dto.PaymentConfirmRequest;
import com.ttak.order.dto.PaymentConfirmResponse;
import com.ttak.order.service.PaymentConfirmService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 결제 API (api.md 3.4, 4.8, 4.8-3). /api/** 라서 회원만 (SecurityConfig) */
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

    /**
     * 결제 다시 확인 (FR-ORD-10, api.md 4.8-3). 주문 내역의 "결제 확인 중" 주문에서 부른다.
     * 요청 본문 없음: 서버에 저장된 키·금액으로 확인한다 (사용자가 보낸 값을 믿지 않음). 응답은 승인 API와 같다
     */
    @PostMapping("/{paymentId}/recheck")
    public ApiResponse<PaymentConfirmResponse> recheck(@AuthenticationPrincipal AuthUser user,
                                                       @PathVariable long paymentId) {
        return ApiResponse.ok(paymentConfirmService.recheck(user.id(), paymentId));
    }
}

