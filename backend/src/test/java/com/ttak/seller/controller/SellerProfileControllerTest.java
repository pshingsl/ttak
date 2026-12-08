package com.ttak.seller.controller;

import com.ttak.IntegrationTest;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.service.SignupService;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.seller.dto.SellerApplicationRequest;
import com.ttak.seller.service.SellerApplicationService;
import com.ttak.seller.service.SellerReviewService;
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

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 판매자 API의 2층 권한 확인(A-01)을 Security부터 DB까지 확인한다.
 * 핵심: 토큰은 그대로인데 DB 상태가 바뀌면 결과가 바로 바뀐다.
 */
@IntegrationTest
@Transactional
class SellerProfileControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private SignupService signupService;
    @Autowired private SellerApplicationService sellerApplicationService;
    @Autowired private SellerReviewService sellerReviewService;
    @Autowired private AdminMapper adminMapper;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private long memberId;
    private String memberToken;
    private long adminId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        memberId = signupService.signup(new SignupRequest("profileseller01", "Test1234!", "프로필테스트")).memberId();
        memberToken = jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));

        Admin admin = Admin.create("profileadmin01", "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "프로필관리자", LocalDateTime.of(2026, 12, 8, 10, 0));
        adminMapper.insert(admin);
        adminId = admin.getAdminId();
    }

    @Test
    @DisplayName("[A-01] 판매자 신청을 하지 않은 회원은 403 SELLER_NOT_APPROVED")
    void memberWithoutApplicationIsRejected() throws Exception {
        profile(memberToken)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SELLER_NOT_APPROVED"));
    }

    @Test
    @DisplayName("[A-01] 승인 직후, 토큰을 다시 받지 않아도 같은 토큰으로 판매자 API를 쓸 수 있다")
    void approvalTakesEffectWithoutNewToken() throws Exception {
        long sellerId = applySeller();

        profile(memberToken).andExpect(status().isForbidden());   // 승인 대기: 막힘

        sellerReviewService.approve(adminId, sellerId);

        profile(memberToken)                                      // 같은 토큰: 바로 통과
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellerId").value(sellerId))
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.accountNumberMasked").value("000-***-***123"));
    }

    @Test
    @DisplayName("[S-05] 판매 중지되면, 토큰이 살아 있어도 같은 토큰으로 바로 막힌다 (30분을 기다리지 않음)")
    void stopTakesEffectImmediately() throws Exception {
        long sellerId = applySeller();
        sellerReviewService.approve(adminId, sellerId);
        profile(memberToken).andExpect(status().isOk());

        // 판매 중지 기능(P2)이 아직 없어서 DB를 직접 바꾼다
        jdbcTemplate.update("UPDATE seller SET status = 'STOPPED' WHERE seller_id = ?", sellerId);

        profile(memberToken)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SELLER_NOT_APPROVED"));
    }

    @Test
    @DisplayName("[POL-37] 판매자 정보 응답에 계좌번호 원문이 없다")
    void profileHasNoPlainAccountNumber() throws Exception {
        sellerReviewService.approve(adminId, applySeller());

        String body = profile(memberToken).andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain("0000000000123");
    }

    @Test
    @DisplayName("[API 1.2] 관리자 토큰은 1층(Security)에서 403 FORBIDDEN (판매자 확인까지 가지 않음)")
    void adminTokenIsStoppedBySecurity() throws Exception {
        profile(jwtProvider.createAccessToken(new AuthUser(adminId, UserType.ADMIN)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("[API 1.1] 토큰이 없으면 401")
    void noTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/seller/profile")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("[A-01] 판매자 신청 경로(/api/seller-applications)는 판매자 확인을 받지 않는다 (아직 판매자가 아닌 회원이 씀)")
    void applicationPathIsNotChecked() throws Exception {
        // 신청한 적 없는 회원: 판매자 확인이 걸리면 403, 안 걸리면 신청 상태 조회의 404가 나와야 한다
        mockMvc.perform(get("/api/seller-applications/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SELLER_NOT_FOUND"));
    }

    private long applySeller() {
        return sellerApplicationService.apply(memberId, new SellerApplicationRequest("1234567890", "프로필공방",
                new SellerApplicationRequest.AccountRequest("004", "0000000000123", "홍길동"))).sellerId();
    }

    private ResultActions profile(String token) throws Exception {
        return mockMvc.perform(get("/api/seller/profile").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}