package com.ttak.product.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.product.dto.ProductCreateRequest;
import com.ttak.product.dto.ProductCreateResponse;
import com.ttak.product.service.ProductService;
import com.ttak.seller.controller.CurrentSeller;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 판매자 상품 API (api.md 3.3). /api/seller/** 라서 승인된 판매자만 (SellerAccessInterceptor).
 * 내 상품 목록·수정·판매 중지·삭제(8-4)도 이 클래스에 추가한다.
 */
@RestController
@RequestMapping("/api/seller/products")
@RequiredArgsConstructor
public class SellerProductController {

    private final ProductService productService;

    /** 상품 등록 (api.md 4.5). 201 Created */
    @PostMapping
    public ResponseEntity<ApiResponse<ProductCreateResponse>> create(@CurrentSeller long sellerId,
                                                                     @Valid @RequestBody ProductCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(productService.create(sellerId, request)));
    }
}