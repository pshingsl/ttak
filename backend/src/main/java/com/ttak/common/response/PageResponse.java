package com.ttak.common.response;

import java.util.List;

/**
 * 목록 응답 (api.md 1.5). 모든 목록 API가 이 형식을 쓴다.
 *   { "content": [...], "page": 0, "size": 20, "totalElements": 135, "totalPages": 7 }
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> of(List<T> content, int page, int size, long totalElements) {
        // 올림 나누기: 135개를 20개씩이면 7쪽. (135 + 19) / 20 = 7
        int totalPages = (int) ((totalElements + size - 1) / size);
        return new PageResponse<>(List.copyOf(content), page, size, totalElements, totalPages);
    }
}