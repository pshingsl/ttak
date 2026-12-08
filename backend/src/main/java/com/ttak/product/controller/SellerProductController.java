package com.ttak.product.controller;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.response.ApiResponse;
import com.ttak.common.response.PageResponse;
import com.ttak.product.domain.ProductStatus;
import com.ttak.product.dto.ProductCreateRequest;
import com.ttak.product.dto.ProductCreateResponse;
import com.ttak.product.dto.ProductStatusRequest;
import com.ttak.product.dto.ProductStatusResponse;
import com.ttak.product.dto.ProductUpdateRequest;
import com.ttak.product.dto.SellerProductResponse;
import com.ttak.product.service.ProductService;
import com.ttak.seller.controller.CurrentSeller;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 판매자 상품 API (api.md 3.3). /api/seller/** 라서 승인된 판매자만 (SellerAccessInterceptor).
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

    /**
     * 내 상품 목록 (api.md 4.5-2). status 없으면 판매 중·중지 모두.
     * status=DELETED는 받지 않는다: 삭제한 상품은 판매자에게도 보이지 않는다 (FR-PRD-05)
     */
    @GetMapping
    public ApiResponse<PageResponse<SellerProductResponse>> myProducts(
            @CurrentSeller long sellerId,
            @RequestParam(required = false) ProductStatus status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "0 이상이어야 합니다") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "1 이상이어야 합니다")
            @Max(value = 100, message = "100 이하여야 합니다") int size) {
        if (status == ProductStatus.DELETED) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "status=DELETED");
        }
        return ApiResponse.ok(productService.getMyProducts(sellerId, status, page, size));
    }

    /** 수정 (FR-PRD-02) */
    @PutMapping("/{productId}")
    public ApiResponse<ProductStatusResponse> update(@CurrentSeller long sellerId, @PathVariable long productId,
                                                     @Valid @RequestBody ProductUpdateRequest request) {
        return ApiResponse.ok(productService.update(sellerId, productId, request));
    }

    /** 판매 중지·재개 (FR-PRD-02) */
    @PatchMapping("/{productId}/status")
    public ApiResponse<ProductStatusResponse> changeStatus(@CurrentSeller long sellerId, @PathVariable long productId,
                                                           @Valid @RequestBody ProductStatusRequest request) {
        return ApiResponse.ok(productService.changeStatus(sellerId, productId, ProductStatus.valueOf(request.status())));
    }

    /** 삭제 (FR-PRD-05). 상태만 DELETED */
    @DeleteMapping("/{productId}")
    public ApiResponse<ProductStatusResponse> delete(@CurrentSeller long sellerId, @PathVariable long productId) {
        return ApiResponse.ok(productService.delete(sellerId, productId));
    }
}