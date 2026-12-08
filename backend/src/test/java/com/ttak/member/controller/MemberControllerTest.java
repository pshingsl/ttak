package com.ttak.member.controller;

import com.jayway.jsonpath.JsonPath;
import com.ttak.IntegrationTest;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.service.SignupService;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * GET /api/me를 Security, JWT 필터, DB까지 모두 거쳐서 확인한다.
 * <p>
 * 토큰은 로그인 API로 받지 않고 JwtProvider로 바로 만든다.
 * 이 테스트가 보려는 것은 /api/me이고, 로그인은 AuthControllerLoginTest가 이미 확인한다.
 * (로그인을 거치면 로그인 시도 제한 같은 다른 기능이 이 테스트 결과에 끼어든다)
 */
@IntegrationTest
@Transactional
class MemberControllerTest {

    private static final String LOGIN_ID = "metest01";

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private SignupService signupService;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private long memberId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        memberId = signupService.signup(new SignupRequest(LOGIN_ID, "Test1234!", "내정보테스트")).memberId();
    }

    @Test
    @DisplayName("[API 4.2-1] 내 토큰으로 내 정보를 받는다")
    void returnsMyInfo() throws Exception {
        me(memberToken(memberId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.memberId").value(memberId))
                .andExpect(jsonPath("$.data.loginId").value(LOGIN_ID))
                .andExpect(jsonPath("$.data.nickname").value("내정보테스트"))
                .andExpect(jsonPath("$.data.isSeller").value(false))
                .andExpect(jsonPath("$.data.sellerStatus").doesNotExist());
    }

    @Test
    @DisplayName("[conventions 9장] 응답에는 정해 둔 필드만 있고, 비밀번호 해시는 어디에도 없다")
    void responseHasOnlyAllowedFields() throws Exception {
        String body = me(memberToken(memberId)).andReturn().getResponse().getContentAsString();

        // 1) 필드 목록을 정확히 고정한다. Member를 그대로 돌려주는 실수를 하면 passwordHash, status 등이 늘어나서 여기서 걸린다.
        //    #7에서 isSeller를 추가할 때 이 줄도 같이 고쳐야 한다 (일부러: 응답 필드 추가를 의식하게)
        Map<String, Object> data = JsonPath.read(body, "$.data");
        //    7-6에서 isSeller, sellerStatus를 추가했다 (A-01). 필드를 더 늘릴 때도 이 줄을 같이 고친다
        assertThat(data).containsOnlyKeys("memberId", "loginId", "nickname", "isSeller", "sellerStatus");


        // 2) 혹시 필드 이름이 바뀌어 들어가도 잡히게, 본문 전체에서 BCrypt 해시의 시작 문자열을 찾는다
        assertThat(body).doesNotContain("$2a$", "passwordHash");
    }

    @Test
    @DisplayName("[API 1.1] 토큰이 없으면 401 UNAUTHORIZED")
    void noTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("[API 4.2-1] 토큰이 살아 있어도 탈퇴한 회원이면 401 MEMBER_WITHDRAWN")
    void withdrawnMemberIsRejected() throws Exception {
        String token = memberToken(memberId);
        // 탈퇴 기능(P3)이 아직 없어서 DB를 직접 바꾼다
        jdbcTemplate.update("UPDATE member SET status = 'WITHDRAWN' WHERE member_id = ?", memberId);

        me(token)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("MEMBER_WITHDRAWN"));
    }

    @Test
    @DisplayName("[API 4.2-1] 서명은 맞는데 없는 회원의 토큰이면 401 UNAUTHORIZED")
    void tokenForMissingMemberIsUnauthorized() throws Exception {
        me(memberToken(999_999L))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
    }

    // 관리자 토큰으로 /api/me → 403은 AdminLoginControllerTest.adminTokenIsAdminOnly가 이미 확인한다

    private String memberToken(long id) {
        return jwtProvider.createAccessToken(new AuthUser(id, UserType.MEMBER));
    }

    private ResultActions me(String token) throws Exception {
        return mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}