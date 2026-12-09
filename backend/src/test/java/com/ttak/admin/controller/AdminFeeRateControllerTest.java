package com.ttak.admin.controller;

import com.ttak.IntegrationTest;
import com.ttak.TestClockConfiguration;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.common.time.TestClock;
import com.ttak.order.OrderTestData;
import com.ttak.order.dto.OrderCreateRequest;
import com.ttak.order.dto.ShippingAddressRequest;
import com.ttak.order.service.OrderService;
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

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 관리자 수수료율 등록·이력 (FR-ADM-01, POL-03, POL-36, api.md 4.15).
 * 지금 = 2026-12-07 10:00 (TestClock). 의류 초기 요율 1200, 식품 800 (V6).
 */
@IntegrationTest
@Transactional
class AdminFeeRateControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private AdminMapper adminMapper;
    @Autowired private TestClock clock;
    @Autowired private OrderService orderService;

    private MockMvc mockMvc;
    private long adminId;
    private String adminToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        clock.reset(TestClockConfiguration.START);
        Admin admin = Admin.create("feerateadmin01", "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "요율관리자", LocalDateTime.of(2026, 12, 7, 10, 0));
        adminMapper.insert(admin);
        adminId = admin.getAdminId();
        adminToken = jwtProvider.createAccessToken(new AuthUser(adminId, UserType.ADMIN));
    }

    // =================================================================
    // 등록
    // =================================================================

    @Test
    @DisplayName("[FR-ADM-01, POL-36] 등록하면 201, 등록자가 남고, 같은 트랜잭션에 작업 기록(직전 1200 → 1300)이 남는다")
    void register() throws Exception {
        long feeRateId = registerOk(1, 1300, "2027-01-01T00:00:00", false);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT created_by FROM fee_rate WHERE fee_rate_id = ?", Long.class, feeRateId)).isEqualTo(adminId);

        Map<String, Object> log = jdbcTemplate.queryForMap("""
                SELECT action_type,
                       JSON_UNQUOTE(JSON_EXTRACT(before_value, '$.rateBps')) AS before_rate,
                       JSON_UNQUOTE(JSON_EXTRACT(after_value, '$.rateBps'))  AS after_rate,
                       JSON_UNQUOTE(JSON_EXTRACT(after_value, '$.validFrom')) AS valid_from
                FROM admin_audit_log WHERE target_type = 'FEE_RATE' AND target_id = ?""", feeRateId);
        assertThat(log.get("action_type")).isEqualTo("FEE_RATE_CHANGE");
        assertThat(log.get("before_rate")).isEqualTo("1200");
        assertThat(log.get("after_rate")).isEqualTo("1300");
        assertThat(log.get("valid_from")).isEqualTo("2027-01-01T00:00");
    }

    @Test
    @DisplayName("[POL-03, 9-7] 5%p 비교는 '지금 요율'이 아니라 새 요율 시작 직전의 요율(예약 포함)과 한다")
    void comparesWithRateJustBefore() throws Exception {
        // given: 지금 12%, 2027-01-01부터 20% 예약 (확인하고 등록)
        registerOk(1, 2000, "2027-01-01T00:00:00", true);

        // 2027-02-01부터 13%: 지금(12%)과는 1%p지만, 직전(20%)과 7%p → 확인 필요
        register(1, 1300, "2027-02-01T00:00:00", false)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("FEE_RATE_LARGE_CHANGE"));
        registerOk(1, 1300, "2027-02-01T00:00:00", true);

        // 예약보다 앞인 2026-12-20부터 12.5%: 직전은 지금 요율(12%) → 0.5%p라 확인 없이 된다
        registerOk(1, 1250, "2026-12-20T00:00:00", false);
    }

    @Test
    @DisplayName("[POL-03] 직전 요율과 정확히 5%p 차이도 확인이 필요하다 (1200 → 1700)")
    void exactlyFivePointsNeedsConfirm() throws Exception {
        register(1, 1700, "2027-01-01T00:00:00", false)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("FEE_RATE_LARGE_CHANGE"));
    }

    @Test
    @DisplayName("[ERD uk_fee_rate_active] 같은 카테고리·같은 시작 시각이면 409 FEE_RATE_START_DUPLICATED")
    void duplicatedStart() throws Exception {
        registerOk(1, 1300, "2027-01-01T00:00:00", false);

        register(1, 1350, "2027-01-01T00:00:00", false)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("FEE_RATE_START_DUPLICATED"));
    }

    @Test
    @DisplayName("[POL-03] 시작이 지금이거나 과거면 409, 30% 초과면 400, 없는 카테고리면 404, 시작이 빠지면 400")
    void invalidRequests() throws Exception {
        register(1, 1300, "2026-12-07T10:00:00", false)   // 지금과 같은 시각도 안 된다
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("FEE_RATE_START_IN_PAST"));
        register(1, 3001, "2027-01-01T00:00:00", true)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("FEE_RATE_INVALID"));
        register(999, 1300, "2027-01-01T00:00:00", false)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("CATEGORY_NOT_FOUND"));
        mockMvc.perform(post("/api/admin/fee-rates").header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\": 1, \"rateBps\": 1300}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("validFrom"));
    }

    @Test
    @DisplayName("[9-7 트러블슈팅] confirmLargeChange를 안 보내면 '확인 안 함'(false)으로 본다 (Jackson 3 기본형 오류 방지)")
    void confirmLargeChangeIsOptional() throws Exception {
        mockMvc.perform(post("/api/admin/fee-rates").header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\": 1, \"rateBps\": 1300, \"validFrom\": \"2027-01-01T00:00:00\"}"))
                .andExpect(status().isCreated());

        // 안 보냈는데 큰 변경이면, false로 봤으니 확인 요구가 나와야 한다
        mockMvc.perform(post("/api/admin/fee-rates").header(HttpHeaders.AUTHORIZATION, bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"categoryId\": 1, \"rateBps\": 1900, \"validFrom\": \"2027-02-01T00:00:00\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("FEE_RATE_LARGE_CHANGE"));
    }

    @Test
    @DisplayName("[API 1.2] 회원 토큰으로 등록하면 403")
    void memberCannotRegister() throws Exception {
        long memberId = new OrderTestData(jdbcTemplate).member("feeratemember01");
        String memberToken = jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));

        register(memberToken, 1, 1300, "2027-01-01T00:00:00", false).andExpect(status().isForbidden());
    }

    // =================================================================
    // 이력, 주문과 이어지는지
    // =================================================================

    @Test
    @DisplayName("[FR-ADM-01] 이력: 카테고리별로 늦게 시작하는 것부터. 초기 요율은 등록자가 없다. 카테고리를 빼면 전체")
    void history() throws Exception {
        long reserved = registerOk(1, 1300, "2027-01-01T00:00:00", false);

        mockMvc.perform(get("/api/admin/fee-rates").param("categoryId", "1")
                        .header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].feeRateId").value(reserved))
                .andExpect(jsonPath("$.data[0].createdBy").value(adminId))
                .andExpect(jsonPath("$.data[-1].rateBps").value(1200))
                .andExpect(jsonPath("$.data[-1].createdBy").doesNotExist());   // null은 JSON에서 값 없음

        mockMvc.perform(get("/api/admin/fee-rates").header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(jsonPath("$.data.length()", greaterThanOrEqualTo(4)));   // 초기 3개 + 방금 1개
    }

    @Test
    @DisplayName("[POL-05] 등록한 요율이 시작된 뒤에 들어온 주문은 새 요율을 복사한다 (등록 → 주문이 이어지는지)")
    void orderAfterStartUsesNewRate() throws Exception {
        // given: 식품 800 → 900, 2026-12-08 00:00부터 (1%p라 확인 없음)
        registerOk(2, 900, "2026-12-08T00:00:00", false);
        OrderTestData data = new OrderTestData(jdbcTemplate);
        long buyer = data.member("feeratebuyer01");
        long bread = data.product(data.seller("feerateseller01", "8484848401"));
        jdbcTemplate.update("UPDATE product SET category_id = 2 WHERE product_id = ?", bread);
        long cartItem = data.cartItem(buyer, bread, 1);

        // when: 하루가 지나 12-08 10:00에 주문
        clock.advance(Duration.ofDays(1));
        orderService.create(buyer, new OrderCreateRequest(List.of(cartItem),
                new ShippingAddressRequest("홍길동", "01000000000", "01234", "서울시 테스트구 가짜로 1", null)));

        // then
        assertThat(jdbcTemplate.queryForObject(
                "SELECT fee_rate_bps FROM order_item WHERE product_id = ?", Integer.class, bread)).isEqualTo(900);
    }

    // =================================================================

    private long registerOk(long categoryId, int rateBps, String validFrom, boolean confirm) throws Exception {
        String body = register(categoryId, rateBps, validFrom, confirm)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) com.jayway.jsonpath.JsonPath.read(body, "$.data.feeRateId")).longValue();
    }

    private ResultActions register(long categoryId, int rateBps, String validFrom, boolean confirm) throws Exception {
        return register(adminToken, categoryId, rateBps, validFrom, confirm);
    }

    private ResultActions register(String token, long categoryId, int rateBps, String validFrom, boolean confirm)
            throws Exception {
        return mockMvc.perform(post("/api/admin/fee-rates")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"categoryId": %d, "rateBps": %d, "validFrom": "%s", "confirmLargeChange": %s}
                        """.formatted(categoryId, rateBps, validFrom, confirm)));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}