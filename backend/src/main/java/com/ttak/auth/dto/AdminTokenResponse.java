package com.ttak.auth.dto;

/**
 * 관리자 로그인 응답 (api.md 3.1, FR-AUTH-04).
 * 회원과 달리 Refresh Token이 없다. 30분이 지나면 다시 로그인한다 (ERD refresh_token, 6-1 결정).
 * 관리자 권한은 판매자 승인과 수수료율 변경까지 할 수 있어서, 토큰을 도난당해도 쓸 수 있는 시간을 짧게 둔다.
 */
public record AdminTokenResponse(String accessToken, long expiresIn, AdminSummary admin) {

    /** 화면 위쪽에 "관리자 ○○" 표시용. Admin을 그대로 쓰지 않는다 (passwordHash). */
    public record AdminSummary(long adminId, String name) {
    }

    /** Access Token이 로그에 찍히지 않게 (TokenResponsesTest가 확인) */
    @Override
    public String toString() {
        return "AdminTokenResponse[accessToken=***, expiresIn=" + expiresIn + ", admin=" + admin + "]";
    }
}