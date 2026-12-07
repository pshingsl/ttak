package com.ttak.auth.dto;

/** 아이디 중복 확인 응답 (api.md 4.1-2). */
public record LoginIdExistsResponse(boolean exists) {
}
