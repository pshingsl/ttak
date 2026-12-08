package com.ttak.seller.controller;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 컨트롤러 파라미터에 "지금 요청한 승인된 판매자의 sellerId"를 넣어 달라는 표시.
 *
 *   @GetMapping("/profile")
 *   public ApiResponse<...> profile(@CurrentSeller long sellerId) { ... }
 *
 * /api/seller/** 경로에서만 쓸 수 있다. 그 경로에서 SellerAccessInterceptor가 승인 여부를 확인하고 sellerId를 저장해 둔다.
 * 다른 경로에서 쓰면 CurrentSellerArgumentResolver가 500을 낸다 (판매자 확인 없이 판매자 API를 만드는 실수를 막음).
 *
 * @Target(PARAMETER): 메서드 파라미터에만 붙일 수 있다
 * @Retention(RUNTIME): 실행 중에도 남아 있어서 Spring이 읽을 수 있다 (기본값 CLASS면 실행 중에는 사라짐)
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface CurrentSeller {
}