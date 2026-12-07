package com.ttak.auth.controller;

import com.ttak.IntegrationTest;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.common.security.JwtProvider;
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

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@Transactional
class AdminLoginControllerTest {

    private static final String LOGIN_ID = "admintest01";
    private static final String PASSWORD = "admin-password-123";

    @Autowired private WebApplicationContext context;
    @Autowired private AdminMapper adminMapper;
    @Autowired private PasswordEncoder passwordEncoder;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        adminMapper.insert(Admin.create(LOGIN_ID, passwordEncoder.encode(PASSWORD), "테스트관리자",
                LocalDateTime.of(2026, 12, 8, 10, 0)));
    }

    @Test
    @DisplayName("[FR-AUTH-04] 관리자 로그인은 Access Token만 주고, Refresh Token 쿠키는 보내지 않는다")
    void adminLoginReturnsAccessTokenOnly() throws Exception {
        adminLogin(LOGIN_ID, PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.admin.name").value("테스트관리자"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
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

    private ResultActions adminLogin(String loginId, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/admin/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"loginId": "%s", "password": "%s"}
                        """.formatted(loginId, password)));
    }
}