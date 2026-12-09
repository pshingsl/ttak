package com.ttak.order.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.security.AuthUser;
import com.ttak.order.dto.CartItemAddRequest;
import com.ttak.order.dto.CartItemQuantityRequest;
import com.ttak.order.dto.CartItemResponse;
import com.ttak.order.dto.CartResponse;
import com.ttak.order.service.CartService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 장바구니 API (api.md 3.4, 4.6-3).
 * /api/** 라서 SecurityConfig가 회원(MEMBER)만 들여보낸다: 토큰 없으면 401, 관리자 토큰이면 403.
 * 판매자도 회원이라 장바구니를 쓸 수 있다. 자기 상품만 막는다 (POL-38, 서비스)
 */
@RestController
@RequestMapping("/api/cart-items")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;

    @GetMapping
    public ApiResponse<CartResponse> myCart(@AuthenticationPrincipal AuthUser user) {
        return ApiResponse.ok(cartService.getCart(user.id()));
    }

    /** 담기. 새 줄이든 수량 더하기든 200 (api.md 4.6-3) */
    @PostMapping
    public ApiResponse<CartItemResponse> add(@AuthenticationPrincipal AuthUser user,
                                             @Valid @RequestBody CartItemAddRequest request) {
        return ApiResponse.ok(cartService.add(user.id(), request));
    }

    @PatchMapping("/{cartItemId}")
    public ApiResponse<CartItemResponse> changeQuantity(@AuthenticationPrincipal AuthUser user,
                                                        @PathVariable long cartItemId,
                                                        @Valid @RequestBody CartItemQuantityRequest request) {
        return ApiResponse.ok(cartService.changeQuantity(user.id(), cartItemId, request.quantity()));
    }

    @DeleteMapping("/{cartItemId}")
    public ApiResponse<Void> remove(@AuthenticationPrincipal AuthUser user, @PathVariable long cartItemId) {
        cartService.remove(user.id(), cartItemId);
        return ApiResponse.ok();
    }
}