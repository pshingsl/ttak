package com.ttak.auth.dto;

import com.ttak.auth.service.AdminIssuedTokens;
import com.ttak.auth.service.AdminRefreshTokenGrant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.time.Duration;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 로그인 응답의 toString()에 Access Token이 나오지 않는지 (NFR-SEC-08, conventions.md 10장).
 * record는 기본 toString()이 모든 값을 출력해서, 누가 log.info("응답: {}", response)를 쓰면 토큰이 로그에 남는다.
 * 그래서 두 응답은 toString()을 직접 만들어 토큰을 가렸다. 그 코드가 지워지지 않게 확인한다.
 */
class TokenResponsesTest {

    private static final String TOKEN = "eyJhbGciOiJIUzI1NiJ9.secret-payload.signature";

    @Test
    @DisplayName("[NFR-SEC-08] 회원 로그인 응답의 toString()에 Access Token이 없다")
    void memberTokenIsMasked() {
        TokenResponse response = new TokenResponse(TOKEN, 1800,
                new TokenResponse.MemberSummary(1L, "테스트회원"));

        assertThat(response.toString()).doesNotContain(TOKEN).contains("1800");
    }

    @Test
    @DisplayName("[NFR-SEC-08] 관리자 로그인 응답의 toString()에 Access Token이 없다")
    void adminTokenIsMasked() {
        AdminTokenResponse response = new AdminTokenResponse(TOKEN, 1800,
                new AdminTokenResponse.AdminSummary(1L, "관리자"));

        assertThat(response.toString()).doesNotContain(TOKEN).contains("1800");
    }


    @Test
    @DisplayName("[NFR-SEC-08] 관리자 발급 결과(AdminIssuedTokens, AdminRefreshTokenGrant)의 toString()에 Refresh Token 원문이 없다")
    void adminRefreshTokenIsMasked() {
        String refresh = "admin-refresh-token-raw-value-0000000000000";
        AdminIssuedTokens issued = new AdminIssuedTokens(
                new AdminTokenResponse(TOKEN, 1800, new AdminTokenResponse.AdminSummary(1L, "관리자")),
                refresh, Duration.ofHours(8));
        AdminRefreshTokenGrant grant = new AdminRefreshTokenGrant(1L, refresh, Duration.ofHours(8));

        assertThat(issued.toString()).doesNotContain(TOKEN, refresh);
        assertThat(grant.toString()).doesNotContain(refresh).contains("adminId=1");
    }
}