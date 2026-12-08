package com.ttak.product.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 상품 목록 검색 조건 (GET /api/products?categoryId=&keyword=&page=&size=, api.md 4.6).
 *
 * [쿼리 파라미터를 record 하나로 받는 이유]
 * 컨트롤러에서 @Valid ProductSearchRequest로 받으면, Spring이 파라미터 이름(categoryId, keyword...)으로 이 record를 만든다.
 * 검증 실패는 BindException → 400 INVALID_INPUT + fields (회원가입 요청과 같은 형식).
 * @RequestParam을 4개 나열하는 것보다 규칙(공백 제거, 기본값)을 한곳에 둘 수 있다.
 *
 * [keyword의 @Size(min = 1)]
 * 공백을 지운 뒤 빈 값이면 400 (api.md 4.6 "1~50자"). 파라미터를 아예 안 보내면 null이라 검색하지 않는다.
 * @Size는 null을 통과시켜서, "안 보냄"과 "빈 값"이 구분된다.
 */
public record ProductSearchRequest(

        @Positive(message = "올바른 카테고리가 아닙니다")
        Long categoryId,

        @Size(min = 1, max = 50, message = "1~50자여야 합니다")
        String keyword,

        @Min(value = 0, message = "0 이상이어야 합니다")
        Integer page,

        @Min(value = 1, message = "1 이상이어야 합니다")
        @Max(value = 100, message = "100 이하여야 합니다")
        Integer size
) {
    private static final int DEFAULT_SIZE = 20;   // api.md 1.5

    public ProductSearchRequest {
        keyword = keyword == null ? null : keyword.strip();
        page = page == null ? 0 : page;
        size = size == null ? DEFAULT_SIZE : size;
    }
}