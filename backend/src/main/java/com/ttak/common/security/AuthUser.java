package com.ttak.common.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.List;

/**
 * 로그인한 사람. JWT 필터가 토큰에서 꺼내 SecurityContext에 넣는다.
 *
 * 컨트롤러에서는 이렇게 받아 쓴다 (6-7부터):
 *   public ApiResponse<MeResponse> me(@AuthenticationPrincipal AuthUser user) { ... user.id() ... }
 *
 * 이름, 닉네임 같은 정보는 넣지 않는다. 토큰에 들어가는 정보는 누구나 읽을 수 있고(서명은 위조만 막지 내용을 숨기지 않음),
 * 바뀌어도 토큰이 만료될 때까지 옛날 값이 남기 때문이다. 필요하면 id로 DB에서 읽는다.
 *
 * @param id   회원이면 member_id, 관리자면 admin_id
 * @param type 회원인지 관리자인지. id만으로는 구분할 수 없다 (회원 1번과 관리자 1번이 둘 다 있을 수 있음)
 */
public record AuthUser(long id, UserType type) {
    /** Spring Security에 넘길 권한 목록. 우리는 사람마다 권한이 정확히 하나다. */
    public List<GrantedAuthority> authorities() {
        return List.of(new SimpleGrantedAuthority(type.role()));
    }
}
