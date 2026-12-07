package com.ttak.common.security;

/**
 * 로그인한 사람의 종류. Access Token 안에 이 값이 들어간다 (api.md 1.2).
 *
 * 판매자는 여기 없다. 판매자도 "회원"이고, 판매자인지는 토큰이 아니라
 * 요청마다 DB에서 확인한다 (설계 재검토 A-01).
 * 토큰에 판매자 여부를 넣으면, 승인 직후에는 토큰을 다시 받을 때까지 판매자 API를 못 쓰고,
 * 판매가 중지된 뒤에도 토큰이 만료될 때까지(최대 30분) 판매자 API를 쓸 수 있기 때문이다.
 */
public enum UserType {
    MEMBER("ROLE_MEMBER"),
    ADMIN("ROLE_ADMIN");

    private final String role;
    
    /**
     * Spring Security가 쓰는 권한 이름.
     * SecurityConfig의 hasRole("MEMBER")는 내부적으로 "ROLE_MEMBER"를 찾는다.
     * (hasRole은 앞에 "ROLE_"을 자동으로 붙이는 규칙이 있다)
     */
    UserType(String role) {
        this.role = role;
    }

    public String role() {
        return role;
    }
}
