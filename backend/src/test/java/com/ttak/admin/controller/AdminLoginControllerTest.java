package com.ttak.admin.controller;

import com.ttak.IntegrationTest;
import com.ttak.TestClockConfiguration;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.auth.controller.AdminRefreshTokenCookies;
import com.ttak.common.time.TestClock;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 관리자 로그인·재발급·로그아웃 API를 Security, 쿠키, DB까지 거쳐서 확인한다 (FR-AUTH-04, F-0 결정 C).
 * 시작 시각은 TestClockConfiguration.START (2026-12-07 10:00:00)
 */
@IntegrationTest
@Transactional
class AdminLoginControllerTest {

    private static final String LOGIN_ID = "admintest01";
    private static final String PASSWORD = "admin-password-123";

    @Autowired private WebApplicationContext context;
    @Autowired private AdminMapper adminMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TestClock clock;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        clock.reset(TestClockConfiguration.START);   // 다른 테스트가 옮겨 둔 시각에서 시작하지 않게
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        adminMapper.insert(Admin.create(LOGIN_ID, passwordEncoder.encode(PASSWORD), "테스트관리자",
                LocalDateTime.of(2026, 12, 8, 10, 0)));
    }

    @Test
    @DisplayName("[결정 C] 관리자 로그인은 본문에 Access Token, 관리자 쿠키(HttpOnly·Path=/api/auth/admin·8시간)에 Refresh Token을 준다")
    void adminLoginSetsAdminRefreshCookie() throws Exception {
        adminLogin(LOGIN_ID, PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.admin.name").value("테스트관리자"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        startsWith("admin_refresh_token="),
                        containsString("HttpOnly"),
                        containsString("SameSite=Lax"),
                        containsString("Path=/api/auth/admin"),
                        containsString("Max-Age=28800"))));
    }

    @Test
    @DisplayName("[결정 C] 3시간 뒤 재발급하면 새 Access Token과 새 쿠키를 주고, 쿠키 Max-Age는 남은 5시간이다 (늘어나지 않음)")
    void adminRefreshKeepsLoginExpiry() throws Exception {
        String oldRefresh = adminRefreshTokenOf(adminLogin(LOGIN_ID, PASSWORD).andReturn());

        clock.advance(Duration.ofHours(3));
        MvcResult result = adminRefresh(oldRefresh)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.admin.name").value("테스트관리자"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=18000")))
                .andReturn();

        assertThat(adminRefreshTokenOf(result)).isNotEqualTo(oldRefresh);
    }

    @Test
    @DisplayName("[API 4.2-2] 관리자 쿠키 없이, 또는 회원 쿠키(refresh_token)로는 관리자 재발급이 안 된다")
    void adminRefreshNeedsAdminCookie() throws Exception {
        String adminRefresh = adminRefreshTokenOf(adminLogin(LOGIN_ID, PASSWORD).andReturn());

        mockMvc.perform(post("/api/auth/admin/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("REFRESH_TOKEN_INVALID"));
        // 같은 값이라도 회원 쿠키 이름으로 오면 관리자 쪽은 못 본다
        mockMvc.perform(post("/api/auth/admin/refresh").cookie(new Cookie("refresh_token", adminRefresh)))
                .andExpect(status().isUnauthorized());
        // 관리자 토큰을 회원 재발급에 넣어도 안 된다 (테이블이 다름)
        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", adminRefresh)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[결정 C] 관리자 로그아웃은 관리자 쿠키를 지우고(Max-Age=0), 그 토큰으로는 재발급할 수 없다. Access Token 없이도 된다")
    void adminLogoutRevokesAndClearsCookie() throws Exception {
        String refreshToken = adminRefreshTokenOf(adminLogin(LOGIN_ID, PASSWORD).andReturn());

        mockMvc.perform(post("/api/auth/admin/logout")
                        .cookie(new Cookie(AdminRefreshTokenCookies.NAME, refreshToken)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        startsWith("admin_refresh_token="),
                        containsString("Path=/api/auth/admin"),
                        containsString("Max-Age=0"))));

        adminRefresh(refreshToken).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[9장] 관리자 로그인 응답 본문에는 비밀번호, 해시, Refresh Token이 없다")
    void adminLoginBodyHasNoSecrets() throws Exception {
        MvcResult result = adminLogin(LOGIN_ID, PASSWORD).andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(PASSWORD, "passwordHash", "$2a$", adminRefreshTokenOf(result));
    }

    @Test
    @DisplayName("[API 1.2] 관리자 토큰으로 관리자 API는 통과하고, 회원 API는 403이다")
    void adminTokenIsAdminOnly() throws Exception {
        String token = com.jayway.jsonpath.JsonPath.read(
                adminLogin(LOGIN_ID, PASSWORD).andReturn().getResponse().getContentAsString(), "$.data.accessToken");

        int adminApi = mockMvc.perform(get("/api/admin/fee-rates").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse().getStatus();
        assertThat(adminApi).isNotIn(401, 403);

        mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("[API 4.1] 관리자 로그인 실패는 회원 로그인 실패와 같은 코드다 (관리자 아이디가 있는지 드러나지 않음)")
    void wrongPasswordIsInvalidCredentials() throws Exception {
        adminLogin(LOGIN_ID, "wrong-password-123")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    @DisplayName("[FR-AUTH-04] 회원 아이디·비밀번호로는 관리자 로그인이 안 된다 (테이블이 다름)")
    void memberCannotLoginAsAdmin() throws Exception {
        adminLogin("nobody-member", PASSWORD)
                .andExpect(status().isUnauthorized());
    }

    private ResultActions adminRefresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/admin/refresh")
                .cookie(new Cookie(AdminRefreshTokenCookies.NAME, refreshToken)));
    }

    private static String adminRefreshTokenOf(MvcResult result) {
        return result.getResponse().getCookie(AdminRefreshTokenCookies.NAME).getValue();
    }

    private ResultActions adminLogin(String loginId, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/admin/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"loginId": "%s", "password": "%s"}
                        """.formatted(loginId, password)));
    }
}