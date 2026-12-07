package com.ttak.auth.dto;

public record AdminTokenResponse(String accessToken, long expiresIn, AdminSummary admin) {

    /** 화면 위쪽에 "관리자 ○○" 표시용. Admin을 그대로 쓰지 않는다 (passwordHash). */
    public record AdminSummary(long adminId, String name) {
    }

    @Override
    public String toString() {
        return "AdminTokenResponse[accessToken=***, expiresIn=" + expiresIn + ", admin=" + admin + "]";
    }
}