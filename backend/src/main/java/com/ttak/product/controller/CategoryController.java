package com.ttak.product.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.product.dto.CategoryResponse;
import com.ttak.product.service.ProductQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 카테고리 목록 (api.md 4.6-2). 공개 */
@RestController
@RequiredArgsConstructor
public class CategoryController {

    private final ProductQueryService productQueryService;

    @GetMapping("/api/categories")
    public ApiResponse<List<CategoryResponse>> categories() {
        return ApiResponse.ok(productQueryService.getCategories());
    }
}