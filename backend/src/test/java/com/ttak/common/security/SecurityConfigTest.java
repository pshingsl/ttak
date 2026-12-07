package com.ttak.common.security;

import com.ttak.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class SecurityConfigTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private FilterChainProxy filterChainProxy;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    /** 보안은 통과했다는 뜻. 아직 컨트롤러가 없어서 지금은 404, 기능을 만들면 200이나 400이 된다. */
    private static ResultMatcher passedSecurity() {
        return result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403);
    }

    @Test
    @DisplayName("[API 1.1] /actuator/health는 로그인 없이 200이다")
    void healthIsPublic() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("[API 1.1] /actuator/prometheus는 로그인 없이 401이고, 공통 응답 형식이다")
    void prometheusIsBlocked() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("[API 1.1] 로그인이 필요한 API를 로그인 없이 부르면 401과 UNAUTHORIZED다")
    void protectedApiWithoutLoginIs401() throws Exception {
        mockMvc.perform(get("/api/seller/settlements"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("[API 1.1] 공개 API는 로그인 없이 보안을 통과한다")
    void publicApisPassSecurity() throws Exception {
        mockMvc.perform(get("/api/products")).andExpect(passedSecurity());
        mockMvc.perform(get("/api/products/1")).andExpect(passedSecurity());
        mockMvc.perform(get("/api/auth/login-ids/testuser01/exists")).andExpect(passedSecurity());
        mockMvc.perform(post("/api/auth/login")).andExpect(passedSecurity());
    }

    @Test
    @DisplayName("[API 1.1] 공개 API도 메서드가 다르면 막는다 (GET만 공개인 상품을 DELETE)")
    void publicApiIsMethodSpecific() throws Exception {
        mockMvc.perform(delete("/api/products/1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[API 1.2] 회원 토큰으로 관리자 API를 부르면 403과 FORBIDDEN이다")
    void memberCannotCallAdminApi() throws Exception {
        mockMvc.perform(get("/api/admin/fee-rates").with(user("1").roles("MEMBER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("[API 1.2] 관리자 토큰으로 회원 API를 부르면 403이다")
    void adminCannotCallMemberApi() throws Exception {
        mockMvc.perform(get("/api/me").with(user("1").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("[API 1.2] 관리자는 관리자 API의 보안을 통과한다")
    void adminCanCallAdminApi() throws Exception {
        mockMvc.perform(get("/api/admin/fee-rates").with(user("1").roles("ADMIN")))
                .andExpect(passedSecurity());
    }

    @Test
    @DisplayName("[API 1.1] 목록에 없는 경로는 기본으로 막는다")
    void unknownPathIsBlocked() throws Exception {
        mockMvc.perform(get("/internal/anything"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[S-02] IP별 요청 수 제한 필터가 JWT 필터보다 앞에 연결되어 있다")
    void rateLimitFilterIsRegisteredBeforeJwtFilter() {
        // Spring Security가 실제로 쓰는 필터 목록을 순서대로 꺼낸다
        List<Class<?>> filters = filterChainProxy.getFilterChains().get(0).getFilters().stream()
                .<Class<?>>map(Object::getClass)
                .toList();

        assertThat(filters).contains(AuthRateLimitFilter.class, JwtAuthenticationFilter.class);
        assertThat(filters.indexOf(AuthRateLimitFilter.class))
                .isLessThan(filters.indexOf(JwtAuthenticationFilter.class));
    }
}