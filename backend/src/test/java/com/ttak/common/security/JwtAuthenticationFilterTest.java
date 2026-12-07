package com.ttak.common.security;

import com.ttak.IntegrationTest;
import com.ttak.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 진짜 Access Token을 Authorization 헤더에 넣었을 때, SecurityConfig 규칙과 함께 바르게 동작하는지 확인한다.
 */
@IntegrationTest
class JwtAuthenticationFilterTest {

    @Autowired
    private WebApplicationContext context;

    /** 앱에 등록된 진짜 JwtProvider. application-test.yml의 비밀키를 쓴다. */
    @Autowired
    private JwtProvider jwtProvider;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("[FR-AUTH-05] 회원 토큰이면 회원 API의 보안을 통과한다")
    void memberTokenPassesMemberApi() throws Exception {
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, bearer(1L, UserType.MEMBER)))
                .andExpect(passedSecurity());
    }

    @Test
    @DisplayName("[FR-AUTH-05] 관리자 토큰이면 관리자 API의 보안을 통과한다")
    void adminTokenPassesAdminApi() throws Exception {
        mockMvc.perform(get("/api/admin/fee-rates").header(HttpHeaders.AUTHORIZATION, bearer(1L, UserType.ADMIN)))
                .andExpect(passedSecurity());
    }

    @Test
    @DisplayName("[API 1.2] 회원 토큰으로 관리자 API를 부르면 403이다")
    void memberTokenOnAdminApiIs403() throws Exception {
        mockMvc.perform(get("/api/admin/fee-rates").header(HttpHeaders.AUTHORIZATION, bearer(1L, UserType.MEMBER)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("[API 1.2] 관리자 토큰으로 회원 API를 부르면 403이다")
    void adminTokenOnMemberApiIs403() throws Exception {
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, bearer(1L, UserType.ADMIN)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("[NFR-SEC-02] 잘못된 토큰으로 회원 API를 부르면 401과 UNAUTHORIZED다")
    void invalidTokenOnProtectedApiIs401() throws Exception {
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("[API 1.1] 잘못된 토큰을 붙여도 공개 API는 쓸 수 있다 (만료된 토큰을 가진 사람도 상품 목록은 봄)")
    void invalidTokenOnPublicApiIsTreatedAsAnonymous() throws Exception {
        mockMvc.perform(get("/api/products").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(passedSecurity());
    }

    @Test
    @DisplayName("[NFR-SEC-02] 'Bearer '로 시작하지 않는 헤더는 토큰으로 보지 않는다")
    void nonBearerHeaderIsIgnored() throws Exception {
        String token = jwtProvider.createAccessToken(new AuthUser(1L, UserType.MEMBER));

        // 토큰 자체는 진짜지만, 앞에 "Bearer "가 없다
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
    }

    private String bearer(long id, UserType type) {
        return "Bearer " + jwtProvider.createAccessToken(new AuthUser(id, type));
    }

    /** 보안은 통과했다는 뜻. 아직 컨트롤러가 없어서 지금은 404, 기능을 만들면 200 등이 된다. */
    private static ResultMatcher passedSecurity() {
        return result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403);
    }
}