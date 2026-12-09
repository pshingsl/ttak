package com.ttak.order.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.response.PageResponse;
import com.ttak.common.security.AuthUser;
import com.ttak.order.dto.OrderCreateRequest;
import com.ttak.order.dto.OrderCreateResponse;
import com.ttak.order.dto.OrderDetailResponse;
import com.ttak.order.dto.OrderSummaryResponse;
import com.ttak.order.service.OrderQueryService;
import com.ttak.order.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** 주문 API (api.md 3.4, 4.7). /api/** 라서 회원만 (SecurityConfig) */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final OrderQueryService orderQueryService;

    /** 주문 생성 (결제 준비). 결제·판매자별 주문·주문 상품이 새로 생겨서 201 */
    @PostMapping
    public ResponseEntity<ApiResponse<OrderCreateResponse>> create(@AuthenticationPrincipal AuthUser user,
                                                                   @Valid @RequestBody OrderCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(orderService.create(user.id(), request)));
    }

    /** 내 주문 목록 (api.md 4.8-1). 결제된 주문만, 최신순. page는 0부터, size 최대 100 (api.md 1.5) */
    @GetMapping
    public ApiResponse<PageResponse<OrderSummaryResponse>> myOrders(
            @AuthenticationPrincipal AuthUser user,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "0 이상이어야 합니다") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "1 이상이어야 합니다")
            @Max(value = 100, message = "100 이하여야 합니다") int size) {
        return ApiResponse.ok(orderQueryService.getMyOrders(user.id(), page, size));
    }

    /** 주문 상세 (api.md 4.8-2). 경로 이름이 paymentId인 이유: 결제 1건 = 구매자가 본 주문 1건 (POL-01) */
    @GetMapping("/{paymentId}")
    public ApiResponse<OrderDetailResponse> myOrder(@AuthenticationPrincipal AuthUser user,
                                                    @PathVariable long paymentId) {
        return ApiResponse.ok(orderQueryService.getMyOrder(user.id(), paymentId));
    }
}