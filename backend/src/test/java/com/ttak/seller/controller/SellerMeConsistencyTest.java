package com.ttak.seller.controller;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * /api/me의 isSeller와 판매자 API 통과 여부가 언제나 같은지 (7-6 결정 1).
 * 판매자 상태가 바뀌는 단계마다 두 API를 같이 불러서 비교한다.
 * 둘이 어긋나면 화면은 판매자 메뉴를 보여주는데 누르면 403이거나, 판매자인데 메뉴가 안 보인다.
 */
@IntegrationTest
@Transactional
class SellerMeConsistencyTest {

    @Autowired private WebApplicationContext context;
    @Autowired private SignupService signupService;
    @Autowired private SellerApplicationService sellerApplicationService;
    @Autowired private SellerReviewService sellerReviewService;
    @Autowired private AdminMapper adminMapper;
    @Autowired private JwtProvider jwtProvider;

    private MockMvc mockMvc;
    private long memberId;
    private String token;
    private long adminId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        memberId = signupService.signup(new SignupRequest("consistency01", "Test1234!", "일치테스트")).memberId();
        token = jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
        Admin admin = Admin.create("consistadmin01", "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "일치관리자", LocalDateTime.of(2026, 12, 8, 10, 0));
        adminMapper.insert(admin);
        adminId = admin.getAdminId();
    }

    @Test
    @DisplayName("[A-01, 7-6] 신청 전 → 대기 → 반려 → 재신청 → 승인, 모든 단계에서 isSeller와 판매자 API 통과가 같다")
    void isSellerMatchesSellerApiAtEveryStep() throws Exception {
        assertConsistent(null, false);                      // 신청 전

        long sellerId = apply();
        assertConsistent("PENDING", false);                 // 대기

        sellerReviewService.reject(adminId, sellerId, "상호 불일치");
        assertConsistent("REJECTED", false);                // 반려

        apply();
        assertConsistent("PENDING", false);                 // 재신청

        sellerReviewService.approve(adminId, sellerId);
        assertConsistent("APPROVED", true);                 // 승인
    }

    /** /api/me의 값과, 같은 토큰으로 부른 판매자 API의 결과가 기대와 같은지 */
    private void assertConsistent(String expectedStatus, boolean expectedSeller) throws Exception {
        String me = mockMvc.perform(get("/api/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse().getContentAsString();
        Boolean isSeller = JsonPath.read(me, "$.data.isSeller");
        String sellerStatus = JsonPath.read(me, "$.data.sellerStatus");

        int sellerApiStatus = mockMvc.perform(get("/api/seller/profile")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn().getResponse().getStatus();

        assertThat(sellerStatus).isEqualTo(expectedStatus);
        assertThat(isSeller).isEqualTo(expectedSeller);
        // 핵심: isSeller가 true면 판매자 API가 200, false면 403
        assertThat(sellerApiStatus).isEqualTo(isSeller ? 200 : 403);
    }

    private long apply() {
        return sellerApplicationService.apply(memberId, new SellerApplicationRequest("8888888888", "일치공방",
                new SellerApplicationRequest.AccountRequest("004", "0000000000123", "홍길동"))).sellerId();
    }
}