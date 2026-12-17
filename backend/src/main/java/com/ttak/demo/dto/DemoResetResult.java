package com.ttak.demo.dto;

import java.util.List;

/**
 * 데모 초기화 결과 (로그용 개수 + 트랜잭션이 끝난 뒤 지울 이미지 파일).
 *
 * @param deletedImageKeys DB에서 지운 데모 이미지의 저장 경로. 파일은 커밋 뒤에 지운다 (먼저 지웠다가 롤백되면 파일만 사라짐)
 */
public record DemoResetResult(int paymentCount, int productCount, List<String> deletedImageKeys) {

    public DemoResetResult {
        deletedImageKeys = List.copyOf(deletedImageKeys);
    }

    public static DemoResetResult nothing() {
        return new DemoResetResult(0, 0, List.of());
    }
}