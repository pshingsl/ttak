package com.ttak.common.security;

import com.ttak.IntegrationTest;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.service.SignupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 진짜 Access Token을 Authorization 헤더에 넣었을 때, SecurityConfig 규칙과 함께 바르게 동작하는지 확인한다.
 *
 * [회원 API 테스트에 진짜 회원을 만드는 이유] (6-7에서 바꿈)
 * /api/me는 토큰을 통과한 뒤 DB에서 회원을 다시 찾는다. 없는 회원이면 서비스가 401을 낸다.
 * 그래서 아무 ID(1번)로 토큰을 만들면, 보안은 통과했는데도 401이 나와 "보안에서 막혔다"와 구분할 수 없다.
 * 진짜 회원으로 토큰을 만들면 200이 나와야 하므로, 보안 통과를 정확히 확인할 수 있다.
 *
 * @Transactional: 만든 회원을 테스트가 끝나면 되돌린다. 다른 테스트에 회원이 남지 않게.
 */
@IntegrationTest
@Transactional
class JwtAuthenticationFilterTest {

    @Autowired
    private WebApplicationContext context;

    /** 앱에 등록된 진짜 JwtProvider. application-test.yml의 비밀키를 쓴다. */
    @Autowired
    private JwtProvider jwtProvider;

    @Autowired
    private SignupService signupService;

    private MockMvc mockMvc;

    /** 이 테스트에서 만든 진짜 회원의 ID */
    private long memberId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        memberId = signupService.signup(new SignupRequest("filtertest01", "Test1234!", "필터테스트")).memberId();
    }

    @Test
    @DisplayName("[FR-AUTH-05] 회원 토큰이면 회원 API의 보안을 통과한다")
    void memberTokenPassesMemberApi() throws Exception {
        // 컨트롤러까지 갔다가 정상 응답이 와야 한다. 401·403이 아닌 것보다 강한 확인
        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, bearer(memberId, UserType.MEMBER)))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("[FR-AUTH-05] 관리자 토큰이면 관리자 API의 보안을 통과한다")
    void adminTokenPassesAdminApi() throws Exception {
        // 수수료율 API는 아직 없어서 404. 만들면 위 회원 테스트처럼 진짜 관리자로 바꾸고 200을 기대한다
        mockMvc.perform(get("/api/admin/fee-rates").header(HttpHeaders.AUTHORIZATION, bearer(1L, UserType.ADMIN)))
                .andExpect(passedSecurity());
    }

    @Test
    @DisplayName("[API 1.2] 회원 토큰으로 관리자 API를 부르면 403이다")
    void memberTokenOnAdminApiIs403() throws Exception {
        mockMvc.perform(get("/api/admin/fee-rates").header(HttpHeaders.AUTHORIZATION, bearer(memberId, UserType.MEMBER)))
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
        // 진짜 회원의 진짜 토큰이라, "Bearer "만 붙이면 200이 나온다. 그래서 401은 정확히 "앞부분이 없어서"다
        String token = jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isUnauthorized());
    }

    private String bearer(long id, UserType type) {
        return "Bearer " + jwtProvider.createAccessToken(new AuthUser(id, type));
    }

    /**
     * 보안은 통과했다는 뜻 (401·403이 아님). 아직 컨트롤러가 없는 API에만 쓴다 (지금은 404).
     * 컨트롤러가 생기면 그 서비스가 401을 낼 수도 있어서 이 확인은 틀린 결과를 낸다 (6-7의 /api/me가 그랬음).
     * 그때는 진짜 데이터를 만들고 200을 기대하도록 바꾼다.
     */
    private static ResultMatcher passedSecurity() {
        return result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403);
    }
}