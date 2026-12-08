package com.ttak.common.demo;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.Set;

/**
 * 데모 계정 설정 (FR-AUTH-07, S-10, application.yml ttak.demo).
 *
 * [아이디로 구분하는 이유]
 * 데모 계정인지 표시하는 컬럼을 테이블에 두면, 실서비스로 바뀐 뒤에도 그 컬럼이 남는다.
 * 설정값이면 목록을 비우는 것만으로 데모 제한이 모두 사라진다 (S-10 결정).
 *
 * @param loginIds            데모 계정 아이디. 비어 있으면 데모 계정이 없는 것
 * @param maxProducts         데모 판매자가 가질 수 있는 상품 수 (삭제된 상품 제외)
 * @param protectedProductIds 삭제·판매 중지할 수 없는 데모 기본 상품 ID (시드 SQL과 맞춤, 8-4)
 */
@ConfigurationProperties(prefix = "ttak.demo")
public record DemoProperties(List<String> loginIds, int maxProducts, List<Long> protectedProductIds) {

    public DemoProperties {
        // 목록을 비우면 null이 들어올 수 있다. 빈 목록으로 바꿔 둔다
        loginIds = loginIds == null ? List.of() : List.copyOf(loginIds);
        protectedProductIds = protectedProductIds == null ? List.of() : List.copyOf(protectedProductIds);
        if (maxProducts <= 0) {
            throw new IllegalArgumentException("ttak.demo.max-products는 0보다 커야 합니다");
        }
    }

    /**
     * 데모 계정인가. 아이디는 대소문자를 구분하지 않는다 (DB 정렬 방식 utf8mb4_0900_ai_ci와 같게).
     * loginId가 null(카카오 회원, P2)이면 데모가 아니다.
     */
    public boolean isDemo(String loginId) {
        if (loginId == null) {
            return false;
        }
        Set<String> lowered = Set.copyOf(loginIds.stream().map(String::toLowerCase).toList());
        return lowered.contains(loginId.toLowerCase());
    }

    /**
     * 데모 기본 상품인가 (S-10: 삭제·판매 중지 불가).
     *
     * [두 조건을 모두 보는 이유] (8-4에서 찾은 함정)
     * ID만 보면, 데모 시드를 넣지 않은 서버에서 진짜 판매자가 처음 등록한 상품(ID 1)이 보호 대상이 된다.
     * 그래서 "데모 판매자의 상품"이면서 "목록에 있는 ID"일 때만 보호한다.
     *
     * @param sellerLoginId 상품 주인의 아이디
     */
    public boolean isProtectedProduct(String sellerLoginId, long productId) {
        return isDemo(sellerLoginId) && protectedProductIds.contains(productId);
    }
}