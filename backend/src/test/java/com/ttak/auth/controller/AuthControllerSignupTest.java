package com.ttak.auth.controller;

import com.ttak.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 회원가입 API와 아이디 중복 확인 API를 Security, 검증, 예외 처리, DB까지 모두 거쳐서 확인한다.
 *
 * @Transactional: MockMvc는 테스트와 같은 스레드에서 요청을 처리해서, 테스트가 끝나면 가입한 회원이 롤백된다.
 * (동시 가입 테스트는 여러 스레드를 쓰기 때문에 롤백이 안 돼서 SignupConcurrencyTest로 따로 뺐다)
 */
@IntegrationTest
@Transactional
class AuthControllerSignupTest {

    private static final String PASSWORD = "Test1234!";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("[FR-AUTH-06] 로그인 없이 가입하면 201과 memberId를 돌려준다")
    void signupSucceeds() throws Exception {
        signup("testuser01", PASSWORD, "테스트회원")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.memberId").isNumber());
    }

    @Test
    @DisplayName("[NFR-SEC-04] DB에는 비밀번호 원문이 아니라 BCrypt 해시가 저장된다")
    void passwordIsStoredAsHash() throws Exception {
        signup("testuser01", PASSWORD, "테스트회원");

        String stored = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM member WHERE login_id = ?", String.class, "testuser01");

        assertThat(stored).isNotEqualTo(PASSWORD).startsWith("$2a$10$");
    }

    @Test
    @DisplayName("[9장] 응답에 비밀번호 원문도, 해시도, passwordHash라는 이름도 없다")
    void responseHasNoPasswordInformation() throws Exception {
        signup("testuser01", PASSWORD, "테스트회원")
                .andExpect(content().string(not(containsString(PASSWORD))))
                .andExpect(content().string(not(containsString("passwordHash"))))
                .andExpect(content().string(not(containsString("$2a$"))));
    }

    @Test
    @DisplayName("[API 4.1-1] 이미 있는 아이디로 가입하면 409와 LOGIN_ID_DUPLICATED다")
    void duplicateLoginIdIs409() throws Exception {
        signup("testuser01", PASSWORD, "테스트회원");

        signup("testuser01", PASSWORD, "다른회원")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("LOGIN_ID_DUPLICATED"));
    }

    @Test
    @DisplayName("[API 4.1-1] 규칙을 어기면 400과 틀린 필드 목록을 돌려주고, 보낸 비밀번호는 응답에 없다")
    void invalidInputIs400() throws Exception {
        signup("AB", "short", "테스트회원")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fields[*].field", hasItem("loginId")))
                .andExpect(jsonPath("$.error.fields[*].field", hasItem("password")))
                .andExpect(content().string(not(containsString("short"))));
    }

    @Test
    @DisplayName("[API 4.1-2] 가입한 아이디는 exists=true, 없는 아이디는 exists=false")
    void existsApi() throws Exception {
        signup("testuser01", PASSWORD, "테스트회원");

        mockMvc.perform(get("/api/auth/login-ids/testuser01/exists"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exists").value(true));

        mockMvc.perform(get("/api/auth/login-ids/nobody01/exists"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.exists").value(false));
    }

    @Test
    @DisplayName("[API 4.1-2] 아이디 규칙에 안 맞는 값으로 확인하면 400이다 ('사용 가능'으로 잘못 보이지 않게)")
    void existsWithInvalidLoginIdIs400() throws Exception {
        mockMvc.perform(get("/api/auth/login-ids/AB/exists"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("loginId"));
    }

    private ResultActions signup(String loginId, String password, String nickname) throws Exception {
        // 텍스트 블록의 %s 자리에 값을 넣어 JSON을 만든다. 이 테스트 값에는 따옴표가 없어서 안전하다.
        String body = """
                {"loginId": "%s", "password": "%s", "nickname": "%s"}
                """.formatted(loginId, password, nickname);

        return mockMvc.perform(post("/api/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}