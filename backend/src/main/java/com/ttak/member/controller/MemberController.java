package com.ttak.member.controller;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.security.AuthUser;
import com.ttak.member.dto.MeResponse;
import com.ttak.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 API (api.md 3.1).
 *
 * [권한 검사가 여기 없는 이유]
 * /api/me는 SecurityConfig의 "/api/**는 MEMBER만" 규칙에 걸린다.
 * 토큰이 없으면 401, 관리자 토큰이면 403이 이 메서드에 오기 전에 나간다.
 * 권한 규칙을 SecurityConfig 한 곳에 모아 두기로 했으므로(#5), 여기서 다시 검사하지 않는다.
 */
@RestController
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    /**
     * 내 정보 (api.md 4.2-1).
     *
     * @AuthenticationPrincipal: JWT 필터가 SecurityContext에 넣어 둔 "로그인한 사람"(AuthUser)을 꺼내 준다.
     *   JwtAuthenticationFilter.authenticate()에서 principal 자리에 AuthUser를 넣었기 때문에 이 타입으로 받을 수 있다.
     *
     * URL이 /api/members/{id}가 아니라 /api/me인 이유:
     *   id를 URL로 받으면 "남의 id를 넣어 보는" 요청을 매번 막아야 한다. 아예 받지 않으면 막을 일이 없다 (NFR-SEC-03).
     */
    @GetMapping("/api/me")
    public ApiResponse<MeResponse> me(@AuthenticationPrincipal AuthUser user) {
        return ApiResponse.ok(memberService.getMe(user.id()));
    }
}