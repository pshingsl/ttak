package com.ttak.seller.dto;

/** 승인·반려 응답 (api.md 4.4): { "sellerId": 10, "status": "APPROVED" } */
public record SellerReviewResponse(long sellerId, String status) {
}