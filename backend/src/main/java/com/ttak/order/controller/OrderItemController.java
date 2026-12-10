package com.ttak.order.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.security.AuthUser;
import com.ttak.order.dto.OrderItemConfirmResponse;
import com.ttak.order.service.OrderItemConfirmService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 주문 상품 API (api.md 3.6). 구매자(로그인한 회원) */
@RestController
@RequestMapping("/api/order-items")
@RequiredArgsConstructor
public class OrderItemController {

    private final OrderItemConfirmService orderItemConfirmService;

    /**
     * 구매 확정 (FR-CNF-01, api.md 4.11). 요청 본문 없음. 200 OK.
     * 배송 완료된 내 주문 상품만. 이미 확정됐으면 200, 처음 값 그대로 (10-4 결정)
     */
    @PostMapping("/{orderItemId}/confirm")
    public ApiResponse<OrderItemConfirmResponse> confirm(@AuthenticationPrincipal AuthUser user,
                                                         @PathVariable long orderItemId) {
        return ApiResponse.ok(orderItemConfirmService.confirmByBuyer(user.id(), orderItemId));
    }
}