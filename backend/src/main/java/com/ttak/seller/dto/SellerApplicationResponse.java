package com.ttak.seller.dto;

/**
 * 판매자 신청 응답 (api.md 4.3). 계좌번호는 가린 값만 (POL-37).
 * status는 Enum 대신 문자열: 응답 JSON 형식이 Enum 이름 변경에 끌려가지 않게 서비스에서 name()으로 바꿔 넣는다.
 */
public record SellerApplicationResponse(long sellerId, String status, String accountNumberMasked) {
}