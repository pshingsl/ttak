package com.ttak.order.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.security.AuthUser;
import com.ttak.order.dto.OrderCreateRequest;
import com.ttak.order.dto.OrderCreateResponse;
import com.ttak.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 주문 API (api.md 3.4, 4.7). /api/** 라서 회원만 (SecurityConfig) */
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    /** 주문 생성 (결제 준비). 결제·판매자별 주문·주문 상품이 새로 생겨서 201 */
    @PostMapping
    public ResponseEntity<ApiResponse<OrderCreateResponse>> create(@AuthenticationPrincipal AuthUser user,
                                                                   @Valid @RequestBody OrderCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(orderService.create(user.id(), request)));
    }
}