package com.ttak.product.dto;

/** 수정·상태 변경·삭제 응답: { "productId": 100, "status": "STOPPED" } */
public record ProductStatusResponse(long productId, String status) {
}