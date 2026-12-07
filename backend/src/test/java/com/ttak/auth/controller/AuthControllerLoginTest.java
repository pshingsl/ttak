package com.ttak.auth.controller;

import com.ttak.IntegrationTest;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.service.SignupService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 로그인, 재발급, 로그아웃 API를 Security, 쿠키, DB까지 모두 거쳐서 확인한다.
 *
 * @ExtendWith(OutputCaptureExtension.class): 테스트 중에 찍힌 로그(콘솔 출력)를 붙잡아,
 * 테스트 메서드에 CapturedOutput으로 넘겨준다. "로그에 비밀번호가 없다"를 확인하는 데 쓴다 (conventions.md 10장).
 */
@IntegrationTest
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class AuthControllerLoginTest {

    private static final String LOGIN_ID = "logintest01";
    private static final String PASSWORD = "Test1234!";

    @Autowired private WebApplicationContext context;
    @Autowired private SignupService signupService;
    @Autowired private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        signupService.signup(new SignupRequest(LOGIN_ID, PASSWORD, "로그인테스트"));
    }

    // =================================================================
    // 로그인
    // =================================================================

    @Test
    @DisplayName("[API 4.1] 로그인하면 본문에 Access Token, 쿠키에 Refresh Token이 오고, 쿠키는 HttpOnly·SameSite=Lax·Path=/api/auth다")
    void loginSucceeds() throws Exception {
        login(LOGIN_ID, PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.data.expiresIn").value(1800))
                .andExpect(jsonPath("$.data.member.nickname").value("로그인테스트"))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
                        containsString("refresh_token="),
                        containsString("HttpOnly"),
                        containsString("SameSite=Lax"),
                        containsString("Path=/api/auth"),
                        containsString("Max-Age=1209600"))));
    }

    @Test
    @DisplayName("[9장] 로그인 응답 본문에는 비밀번호, 해시, Refresh Token이 없다")
    void loginBodyHasNoSecrets() throws Exception {
        MvcResult result = login(LOGIN_ID, PASSWORD).andReturn();
        String refreshToken = result.getResponse().getCookie(RefreshTokenCookies.NAME).getValue();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain(PASSWORD, "passwordHash", "$2a$", refreshToken);
    }

    @Test
    @DisplayName("[FR-AUTH-05] 로그인으로 받은 Access Token으로 회원 API의 보안을 통과한다")
    void accessTokenFromLoginWorks() throws Exception {
        String accessToken = accessTokenOf(login(LOGIN_ID, PASSWORD).andReturn());

        int status = mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andReturn().getResponse().getStatus();

        assertThat(status).isNotIn(401, 403);   // /api/me는 6-7에서 만들어서 지금은 404
    }

    @Test
    @DisplayName("[API 4.1] 비밀번호가 틀린 응답과 없는 아이디의 응답은 완전히 같다")
    void wrongPasswordAndUnknownIdLookTheSame() throws Exception {
        String wrongPassword = login(LOGIN_ID, "Wrong1234!")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
                .andReturn().getResponse().getContentAsString();

        String unknownId = login("nobody99", "Wrong1234!")
                .andReturn().getResponse().getContentAsString();

        assertThat(unknownId).isEqualTo(wrongPassword);
    }

    @Test
    @DisplayName("[10장] DEBUG 로그까지 켜도 로그인 성공·실패 로그에 비밀번호가 남지 않는다")
    void passwordIsNeverLogged(CapturedOutput output) throws Exception {
        // 테스트 프로필은 DEBUG가 꺼져 있어서, 그대로 두면 log.debug(...)로 찍힌 비밀번호를 잡지 못한다.
        // 그래서 이 테스트 동안만 com.ttak 로그를 DEBUG로 켠다. MyBatis의 SQL 로그도 함께 켜진다(매퍼 이름이 com.ttak으로 시작).
        // @TestPropertySource로 켜면 앱이 하나 더 떠서(설정이 달라짐), 이렇게 코드로 잠깐 바꿨다 되돌린다.
        LoggingSystem loggingSystem = LoggingSystem.get(getClass().getClassLoader());
        loggingSystem.setLogLevel("com.ttak", LogLevel.DEBUG);
        try {
            login(LOGIN_ID, PASSWORD);
            login(LOGIN_ID, "Wrong1234!");
        } finally {
            // null로 되돌리면 원래 설정(상위 로거에서 물려받은 수준)으로 돌아간다.
            // finally에 두는 이유: 위에서 예외가 나도 반드시 되돌려야, 다른 테스트에 DEBUG 로그가 쏟아지지 않는다.
            loggingSystem.setLogLevel("com.ttak", null);
        }

        assertThat(output.getAll()).doesNotContain(PASSWORD, "Wrong1234!");
    }

    // =================================================================
    // 재발급
    // =================================================================

    @Test
    @DisplayName("[API 4.2] 쿠키로 재발급하면 새 Access Token과 새 쿠키를 준다")
    void refreshSucceeds() throws Exception {
        String oldRefresh = refreshTokenOf(login(LOGIN_ID, PASSWORD).andReturn());

        MvcResult result = refresh(oldRefresh)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                .andReturn();

        assertThat(refreshTokenOf(result)).isNotEqualTo(oldRefresh);
    }

    @Test
    @DisplayName("[API 4.2] 쿠키 없이 재발급하면 401 REFRESH_TOKEN_INVALID")
    void refreshWithoutCookieIs401() throws Exception {
        mockMvc.perform(post("/api/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("REFRESH_TOKEN_INVALID"));
    }

    @Test
    @DisplayName("[6-4 검토] 탈퇴한 회원은 재발급할 수 없고, 그 로그인 묶음은 모두 무효화된다")
    void withdrawnMemberCannotRefresh() throws Exception {
        String refreshToken = refreshTokenOf(login(LOGIN_ID, PASSWORD).andReturn());
        // 탈퇴 기능(FR-AUTH-08)은 P3라서, 테스트에서는 상태만 직접 바꾼다
        jdbcTemplate.update("UPDATE member SET status = 'WITHDRAWN' WHERE login_id = ?", LOGIN_ID);

        refresh(refreshToken)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("MEMBER_WITHDRAWN"));

        Integer active = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM refresh_token t JOIN member m ON m.member_id = t.member_id
                WHERE m.login_id = ? AND t.revoked_at IS NULL
                """, Integer.class, LOGIN_ID);
        assertThat(active).isZero();
    }

    // =================================================================
    // 로그아웃
    // =================================================================

    @Test
    @DisplayName("[FR-AUTH-03] 로그아웃하면 쿠키를 지우고(Max-Age=0), 그 Refresh Token으로는 재발급할 수 없다")
    void logoutRevokesAndClearsCookie() throws Exception {
        MvcResult loginResult = login(LOGIN_ID, PASSWORD).andReturn();
        String accessToken = accessTokenOf(loginResult);
        String refreshToken = refreshTokenOf(loginResult);

        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .cookie(new Cookie(RefreshTokenCookies.NAME, refreshToken)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

        refresh(refreshToken).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[FR-AUTH-03] Access Token이 만료된 뒤에도 쿠키만으로 로그아웃할 수 있다")
    void logoutWorksWithoutAccessToken() throws Exception {
        String refreshToken = refreshTokenOf(login(LOGIN_ID, PASSWORD).andReturn());

        // Authorization 헤더 없이, 쿠키만 보낸다
        mockMvc.perform(post("/api/auth/logout")
                        .cookie(new Cookie(RefreshTokenCookies.NAME, refreshToken)))
                .andExpect(status().isOk());

        refresh(refreshToken).andExpect(status().isUnauthorized());
    }

    // =================================================================
    // 도우미
    // =================================================================

    private ResultActions login(String loginId, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"loginId": "%s", "password": "%s"}
                        """.formatted(loginId, password)));
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh")
                .cookie(new Cookie(RefreshTokenCookies.NAME, refreshToken)));
    }

    /** 응답의 Set-Cookie에서 Refresh Token 값을 꺼낸다 (MockMvc가 Set-Cookie 헤더를 쿠키 객체로 바꿔 줌) */
    private static String refreshTokenOf(MvcResult result) {
        return result.getResponse().getCookie(RefreshTokenCookies.NAME).getValue();
    }

    /** 응답 본문 JSON에서 accessToken 값만 꺼낸다 */
    private static String accessTokenOf(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.read(body, "$.data.accessToken");
    }
}