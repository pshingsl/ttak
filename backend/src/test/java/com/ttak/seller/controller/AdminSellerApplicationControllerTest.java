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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 관리자 승인·반려·목록 API를 Security, DB, 작업 기록까지 확인한다. */
@IntegrationTest
@Transactional
class AdminSellerApplicationControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private SignupService signupService;
    @Autowired private SellerApplicationService sellerApplicationService;
    @Autowired private AdminMapper adminMapper;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private long adminId;
    private String adminToken;
    private long memberId;
    private long sellerId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        Admin admin = Admin.create("reviewadmin01", "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "검토관리자", LocalDateTime.of(2026, 12, 8, 10, 0));
        adminMapper.insert(admin);
        adminId = admin.getAdminId();
        adminToken = jwtProvider.createAccessToken(new AuthUser(adminId, UserType.ADMIN));

        memberId = signupService.signup(new SignupRequest("reviewseller01", "Test1234!", "검토대상")).memberId();
        sellerId = sellerApplicationService.apply(memberId, new SellerApplicationRequest("1234567890", "검토공방",
                new SellerApplicationRequest.AccountRequest("004", "0000000000123", "홍길동"))).sellerId();
    }

    // =================================================================
    // 승인
    // =================================================================

    @Test
    @DisplayName("[FR-SEL-03] 승인하면 APPROVED, 승인 시각·승인자가 저장되고, 작업 기록이 남는다")
    void approve() throws Exception {
        approve(sellerId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        Map<String, Object> seller = jdbcTemplate.queryForMap(
                "SELECT status, approved_at, reviewed_by FROM seller WHERE seller_id = ?", sellerId);
        assertThat(seller.get("status")).isEqualTo("APPROVED");
        assertThat(seller.get("approved_at")).isNotNull();
        assertThat(((Number) seller.get("reviewed_by")).longValue()).isEqualTo(adminId);

        Map<String, Object> log = auditLogOf(sellerId);
        assertThat(log.get("action_type")).isEqualTo("SELLER_APPROVE");
        assertThat(log.get("before_status")).isEqualTo("PENDING");
        assertThat(log.get("after_status")).isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("[7-1 약점 3] 작업 기록 JSON에는 status만 있고 계좌 정보가 없다")
    void auditLogHasNoAccountInfo() throws Exception {
        approve(sellerId).andExpect(status().isOk());

        String json = jdbcTemplate.queryForObject(
                "SELECT CONCAT(before_value, after_value) FROM admin_audit_log WHERE target_id = ?", String.class, sellerId);
        assertThat(json).doesNotContain("0000000000123", "***", "account");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT JSON_LENGTH(after_value) FROM admin_audit_log WHERE target_id = ?", Integer.class, sellerId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("[API 4.4] 이미 승인된 신청을 다시 승인하면 409 SELLER_NOT_PENDING, 기록은 하나뿐")
    void approveTwiceIsConflict() throws Exception {
        approve(sellerId).andExpect(status().isOk());

        approve(sellerId)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SELLER_NOT_PENDING"));
        assertThat(auditLogCount(sellerId)).isEqualTo(1);
    }

    @Test
    @DisplayName("[API 4.4] 없는 판매자는 404 SELLER_NOT_FOUND")
    void unknownSellerIsNotFound() throws Exception {
        approve(999_999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SELLER_NOT_FOUND"));
    }

    @Test
    @DisplayName("[API 1.2] 회원 토큰으로는 승인할 수 없다 (403)")
    void memberCannotApprove() throws Exception {
        mockMvc.perform(post("/api/admin/seller-applications/{id}/approve", sellerId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer "
                                + jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER))))
                .andExpect(status().isForbidden());
    }

    // =================================================================
    // 반려
    // =================================================================

    @Test
    @DisplayName("[FR-SEL-03] 반려하면 사유가 저장되고, 신청자는 내 신청 상태에서 사유를 본다")
    void rejectShowsReasonToApplicant() throws Exception {
        reject(sellerId, "  사업자번호와 상호가 일치하지 않음  ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        mockMvc.perform(get("/api/seller-applications/me").header(HttpHeaders.AUTHORIZATION, "Bearer "
                        + jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER))))
                .andExpect(jsonPath("$.data.rejectReason").value("사업자번호와 상호가 일치하지 않음"));   // 앞뒤 공백 제거
        assertThat(auditLogOf(sellerId).get("reason")).isEqualTo("사업자번호와 상호가 일치하지 않음");
    }

    @Test
    @DisplayName("[FR-SEL-03] 사유 없이(또는 공백만) 반려하면 400, 상태는 그대로")
    void rejectRequiresReason() throws Exception {
        reject(sellerId, "   ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("reason"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM seller WHERE seller_id = ?", String.class, sellerId)).isEqualTo("PENDING");
    }

    // =================================================================
    // 목록
    // =================================================================

    @Test
    @DisplayName("[API 4.4-1] 승인 대기 목록에 가린 계좌번호와 함께 나오고, 처리하면 빠진다")
    void pendingList() throws Exception {
        list("PENDING")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[?(@.sellerId == %d)].accountNumberMasked".formatted(sellerId))
                        .value("000-***-***123"))
                .andExpect(jsonPath("$.data.page").value(0))
                .andExpect(jsonPath("$.data.size").value(20));

        approve(sellerId).andExpect(status().isOk());

        list("PENDING")
                .andExpect(jsonPath("$.data.content[?(@.sellerId == %d)]".formatted(sellerId)).isEmpty());
    }

    @Test
    @DisplayName("[API 1.5] size가 100을 넘으면 400")
    void sizeOver100IsRejected() throws Exception {
        mockMvc.perform(get("/api/admin/seller-applications").param("size", "101")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest());
    }

    // =================================================================
    // 도우미
    // =================================================================

    private Map<String, Object> auditLogOf(long targetId) {
        return jdbcTemplate.queryForMap("""
                SELECT action_type, reason,
                       before_value ->> '$.status' AS before_status,
                       after_value ->> '$.status' AS after_status
                FROM admin_audit_log WHERE target_type = 'SELLER' AND target_id = ?
                """, targetId);
    }

    private int auditLogCount(long targetId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM admin_audit_log WHERE target_type = 'SELLER' AND target_id = ?",
                Integer.class, targetId);
    }

    private ResultActions approve(long id) throws Exception {
        return mockMvc.perform(post("/api/admin/seller-applications/{id}/approve", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
    }

    private ResultActions reject(long id, String reason) throws Exception {
        return mockMvc.perform(post("/api/admin/seller-applications/{id}/reject", id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"reason": "%s"}
                        """.formatted(reason)));
    }

    private ResultActions list(String status) throws Exception {
        return mockMvc.perform(get("/api/admin/seller-applications").param("status", status)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken));
    }
}