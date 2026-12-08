package com.ttak.product.dto;

/** 카테고리 (GET /api/categories, api.md 4.6-2). 매퍼가 바로 만든다 (CategoryMapper.xml categoryMap) */
public record CategoryResponse(long categoryId, String code, String name) {
}