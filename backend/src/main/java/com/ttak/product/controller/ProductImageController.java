package com.ttak.product.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.product.dto.ProductImageUploadResponse;
import com.ttak.product.service.ProductImageService;
import com.ttak.seller.controller.CurrentSeller;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 상품 이미지 업로드 (api.md 4.5-1).
 * /api/seller/** 라서 SellerAccessInterceptor가 승인된 판매자인지 먼저 확인한다 (A-01, conventions.md 9장).
 *
 * consumes = multipart/form-data: 파일 업로드 요청만 받는다. JSON으로 보내면 415가 아니라 GlobalExceptionHandler 규칙을 따른다.
 * @RequestPart("file"): multipart 요청에서 이름이 file인 부분을 받는다. 없으면 400 (GlobalExceptionHandler).
 */
@RestController
@RequiredArgsConstructor
public class ProductImageController {

    private final ProductImageService productImageService;

    @PostMapping(value = "/api/seller/product-images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<ProductImageUploadResponse>> upload(@CurrentSeller long sellerId,
                                                                          @RequestPart("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(productImageService.upload(sellerId, file)));
    }
}