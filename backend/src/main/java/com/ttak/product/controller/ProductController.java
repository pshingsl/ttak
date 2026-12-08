package com.ttak.product.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.response.PageResponse;
import com.ttak.product.dto.ProductSearchRequest;
import com.ttak.product.dto.PublicProductResponse;
import com.ttak.product.service.ProductQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 공개 상품 API (api.md 3.3, 4.6). SecurityConfig PUBLIC_GET에 있어서 로그인 없이 부를 수 있다.
 *
 * @Valid ProductSearchRequest (어노테이션 없음 = @ModelAttribute):
 * 쿼리 파라미터를 이름이 같은 record 필드에 넣어 준다. ?keyword=지갑 → keyword = "지갑"
 */
@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductQueryService productQueryService;

    @GetMapping
    public ApiResponse<PageResponse<PublicProductResponse>> search(@Valid ProductSearchRequest request) {
        return ApiResponse.ok(productQueryService.search(request));
    }

    @GetMapping("/{productId}")
    public ApiResponse<PublicProductResponse> detail(@PathVariable long productId) {
        return ApiResponse.ok(productQueryService.getProduct(productId));
    }
}