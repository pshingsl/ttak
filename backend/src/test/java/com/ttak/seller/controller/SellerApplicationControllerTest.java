package com.ttak.seller.controller;

import com.ttak.IntegrationTest;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.service.SignupService;
import com.ttak.common.crypto.AccountNumberCipher;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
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

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 판매자 신청 API를 Security, 암호화, DB까지 모두 거쳐서 확인한다. */
@IntegrationTest
@Transactional
class SellerApplicationControllerTest {

    private static final String ACCOUNT = "0000000000123";

    @Autowired private WebApplicationContext context;
    @Autowired private SignupService signupService;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private AccountNumberCipher accountNumberCipher;

    private MockMvc mockMvc;
    private long memberId;
    private String token;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        memberId = signupService.signup(new SignupRequest("sellerapply01", "Test1234!", "신청테스트")).memberId();
        token = tokenOf(memberId);
    }

    // =================================================================
    // 처음 신청
    // =================================================================

    @Test
    @DisplayName("[API 4.3] 신청하면 201, 승인 대기, 가린 계좌번호. 응답 어디에도 원문이 없다")
    void applyReturnsMaskedAccount() throws Exception {
        String body = apply(token, "1234567890", ACCOUNT)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.accountNumberMasked").value("000-***-***123"))
                .andReturn().getResponse().getContentAsString();

        assertThat(body).doesNotContain(ACCOUNT);
    }

    @Test
    @DisplayName("[POL-37] DB에는 암호문이 저장되고, 원문 바이트가 들어 있지 않으며, 풀면 원래 계좌번호다")
    void accountIsStoredEncrypted() throws Exception {
        apply(token, "1234567890", ACCOUNT).andExpect(status().isCreated());

        byte[] stored = jdbcTemplate.queryForObject("""
                SELECT a.account_number_enc FROM seller_account a JOIN seller s ON s.seller_id = a.seller_id
                WHERE s.member_id = ? AND a.active_flag = 1
                """, byte[].class, memberId);

        assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain(ACCOUNT);
        assertThat(accountNumberCipher.decrypt(stored)).isEqualTo(ACCOUNT);
    }

    @Test
    @DisplayName("[API 4.3] 하이픈을 넣어 보내도 숫자만 저장된다")
    void hyphensAreRemoved() throws Exception {
        apply(token, "123-45-67890", "000-000-0000123").andExpect(status().isCreated());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT business_number FROM seller WHERE member_id = ?", String.class, memberId))
                .isEqualTo("1234567890");
    }

    @Test
    @DisplayName("[API 4.3] 형식이 틀리면 400 INVALID_INPUT, 어느 칸인지 fields로 알려준다")
    void invalidInputShowsField() throws Exception {
        apply(token, "1234567890", "12345")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.error.fields[0].field").value("account.accountNumber"));
    }

    @Test
    @DisplayName("[API 4.3] 이미 신청했으면 409 SELLER_ALREADY_APPLIED")
    void cannotApplyTwice() throws Exception {
        apply(token, "1234567890", ACCOUNT).andExpect(status().isCreated());

        apply(token, "1111111111", ACCOUNT)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("SELLER_ALREADY_APPLIED"));
    }

    @Test
    @DisplayName("[E-02] 다른 회원이 승인 대기 중인 사업자번호면 409 BUSINESS_NUMBER_DUPLICATED")
    void businessNumberInUseIsRejected() throws Exception {
        apply(token, "1234567890", ACCOUNT).andExpect(status().isCreated());
        long otherId = signupService.signup(new SignupRequest("sellerapply02", "Test1234!", "다른회원")).memberId();

        apply(tokenOf(otherId), "1234567890", ACCOUNT)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_NUMBER_DUPLICATED"));
    }

    // =================================================================
    // 재신청 (T-73)
    // =================================================================

    @Test
    @DisplayName("[FR-SEL-08] 반려 후 다시 신청하면 승인 대기로 돌아가고, 사유는 지워지고, 이전 계좌는 이력으로 남는다")
    void reapplyAfterReject() throws Exception {
        apply(token, "1234567890", ACCOUNT).andExpect(status().isCreated());
        rejectMySeller("사업자번호와 상호가 일치하지 않음");

        apply(token, "1234567890", "9999999999456")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.accountNumberMasked").value("999-***-***456"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT reject_reason FROM seller WHERE member_id = ?", String.class, memberId)).isNull();
        assertThat(accountCount(null)).isEqualTo(2);   // 전체 계좌: 이전 1 + 현재 1
        assertThat(accountCount(1)).isEqualTo(1);      // 현재 계좌는 하나
    }

    @Test
    @DisplayName("[E-02] 재신청할 때 그 번호를 이미 다른 사람이 쓰면 409이고, 계좌 변경까지 전부 되돌려진다")
    void reapplyRollsBackWhenNumberIsTaken() throws Exception {
        apply(token, "1234567890", ACCOUNT).andExpect(status().isCreated());
        rejectMySeller("남의 사업자번호");
        long ownerId = signupService.signup(new SignupRequest("realowner01", "Test1234!", "진짜주인")).memberId();
        apply(tokenOf(ownerId), "1234567890", ACCOUNT).andExpect(status().isCreated());   // 진짜 주인이 신청

        apply(token, "1234567890", "9999999999456")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_NUMBER_DUPLICATED"));

        // 이전 계좌 끄기도 되돌려져서, 여전히 원래 계좌 하나가 현재 계좌다
        assertThat(accountCount(null)).isEqualTo(1);
        assertThat(accountCount(1)).isEqualTo(1);
    }

    // =================================================================
    // 내 신청 상태
    // =================================================================

    @Test
    @DisplayName("[API 4.3-1] 신청한 적이 없으면 404 SELLER_NOT_FOUND")
    void myApplicationBeforeApplying() throws Exception {
        myApplication()
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("SELLER_NOT_FOUND"));
    }

    @Test
    @DisplayName("[FR-SEL-03] 반려되면 내 신청 상태에서 사유를 볼 수 있다")
    void myApplicationShowsRejectReason() throws Exception {
        apply(token, "1234567890", ACCOUNT).andExpect(status().isCreated());
        rejectMySeller("사업자번호와 상호가 일치하지 않음");

        myApplication()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.rejectReason").value("사업자번호와 상호가 일치하지 않음"))
                .andExpect(jsonPath("$.data.accountNumberMasked").value("000-***-***123"));
    }

    // =================================================================
    // 도우미
    // =================================================================

    /** 관리자 반려(7-4)가 아직 없어서 DB를 직접 바꾼다 */
    private void rejectMySeller(String reason) {
        jdbcTemplate.update("UPDATE seller SET status = 'REJECTED', reject_reason = ? WHERE member_id = ?",
                reason, memberId);
    }

    /** activeFlag가 null이면 전체, 1이면 현재 계좌만 센다 */
    private int accountCount(Integer activeFlag) {
        String sql = "SELECT COUNT(*) FROM seller_account a JOIN seller s ON s.seller_id = a.seller_id WHERE s.member_id = ?"
                + (activeFlag == null ? "" : " AND a.active_flag = 1");
        return jdbcTemplate.queryForObject(sql, Integer.class, memberId);
    }

    private String tokenOf(long id) {
        return jwtProvider.createAccessToken(new AuthUser(id, UserType.MEMBER));
    }

    private ResultActions apply(String accessToken, String businessNumber, String accountNumber) throws Exception {
        return mockMvc.perform(post("/api/seller-applications")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "businessNumber": "%s",
                          "businessName": "테스트공방",
                          "account": { "bankCode": "004", "accountNumber": "%s", "accountHolder": "홍길동" }
                        }
                        """.formatted(businessNumber, accountNumber)));
    }

    private ResultActions myApplication() throws Exception {
        return mockMvc.perform(get("/api/seller-applications/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}