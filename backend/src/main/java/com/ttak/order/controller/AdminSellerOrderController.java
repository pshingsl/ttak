package com.ttak.order.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.security.AuthUser;
import com.ttak.order.dto.SellerOrderDeliverResponse;
import com.ttak.order.service.SellerOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자의 판매자별 주문 처리 (api.md 3.5). /api/admin/** 라서 관리자만 (SecurityConfig).
 * 판매자 승인 API(AdminSellerApplicationController)가 seller 기능에 있는 것처럼, 대상 기능(order)에 둔다.
 */
@RestController
@RequestMapping("/api/admin/seller-orders")
@RequiredArgsConstructor
public class AdminSellerOrderController {

    private final SellerOrderService sellerOrderService;

    /**
     * 배송 완료 처리 (FR-DLV-02). 발송 상태면 기다리지 않고 바로 처리하고, 작업 기록을 남긴다 (E-05).
     * 판매자가 배송 완료를 누르지 않는 주문을 운영자가 마무리할 때 쓴다
     */
    @PostMapping("/{sellerOrderId}/deliver")
    public ApiResponse<SellerOrderDeliverResponse> deliver(@AuthenticationPrincipal AuthUser admin,
                                                           @PathVariable long sellerOrderId) {
        return ApiResponse.ok(sellerOrderService.deliverByAdmin(admin.id(), sellerOrderId));
    }
}