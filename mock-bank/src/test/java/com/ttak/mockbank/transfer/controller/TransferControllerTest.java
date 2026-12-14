package com.ttak.mockbank.transfer.controller;

import com.ttak.mockbank.MockBankTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 모의 은행 API (api.md 3.10, POL-19, POL-20). 핵심:
 *  - 888은 성공으로 기록하고 응답만 늦다 → 정산 서버가 조회하면 성공이 보인다 (조회 없이 다시 보내면 중복 송금)
 *  - 777은 기록하지 않는다 → 조회하면 404
 *  - 같은 멱등 키는 한 번만 처리
 * 테스트마다 멱등 키를 새로 만들어서 서로 섞이지 않게 한다 (DB 정리 없이)
 */
@MockBankTest
class TransferControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    @DisplayName("[POL-19] 그 외 끝자리는 성공 200 + 거래 ID. 같은 키로 조회하면 같은 거래 ID")
    void success() throws Exception {
        String key = newKey();

        String txId = transfer(key, "110123456123", 88_000)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCEEDED"))
                .andExpect(jsonPath("$.bankTransactionId").value(startsWith("MB-")))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"bankTransactionId\":\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/mock-bank/transfers/" + key))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCEEDED"))
                .andExpect(jsonPath("$.bankTransactionId").value(txId));
    }

    @Test
    @DisplayName("[POL-20] 같은 멱등 키로 두 번 보내면 두 번째는 처음 결과를 그대로, 기록은 하나")
    void sameKeyOnce() throws Exception {
        String key = newKey();
        transfer(key, "110123456123", 10_000).andExpect(status().isOk());

        transfer(key, "110123456999", 99_999)   // 내용이 달라도 키가 같으면 처음 결과
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCEEDED"));
        assertThat(count(key)).isEqualTo(1);
    }

    @Test
    @DisplayName("[POL-19] 999는 실패 400 INVALID_ACCOUNT, 기록하고 조회하면 실패")
    void fail() throws Exception {
        String key = newKey();

        transfer(key, "110123456999", 10_000)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("FAILED"))
                .andExpect(jsonPath("$.code").value("INVALID_ACCOUNT"));
        mockMvc.perform(get("/mock-bank/transfers/" + key))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("FAILED"));
    }

    @Test
    @DisplayName("[api.md 3.10] 888은 성공으로 먼저 기록되고 응답은 늦게 온다. 조회하면 성공")
    void successWithoutResponse() throws Exception {
        String key = newKey();

        long started = System.nanoTime();
        transfer(key, "110123456888", 10_000).andExpect(status().isOk());
        long elapsedMillis = (System.nanoTime() - started) / 1_000_000;

        assertThat(elapsedMillis).isGreaterThanOrEqualTo(300);   // application-test.yml no-response-delay
        mockMvc.perform(get("/mock-bank/transfers/" + key))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCEEDED"));
    }

    @Test
    @DisplayName("[POL-19, POL-20] 777은 점검 중 503, 기록하지 않아서 조회하면 404 NOT_FOUND")
    void maintenance() throws Exception {
        String key = newKey();

        transfer(key, "110123456777", 10_000)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.result").value("MAINTENANCE"));
        mockMvc.perform(get("/mock-bank/transfers/" + key))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("NOT_FOUND"));
        assertThat(count(key)).isZero();
    }

    @Test
    @DisplayName("[POL-20] 받은 적 없는 키를 조회하면 404 (정산 서버는 명확한 실패로 봄)")
    void unknownKey() throws Exception {
        mockMvc.perform(get("/mock-bank/transfers/" + newKey()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("잘못된 요청(멱등 키 없음, 금액 0)은 422. 400(송금 실패)과 섞지 않는다")
    void invalidRequest() throws Exception {
        mockMvc.perform(post("/mock-bank/transfers").contentType(MediaType.APPLICATION_JSON)
                        .content(body("110123456123", 10_000)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.result").value("INVALID_REQUEST"));
        transfer(newKey(), "110123456123", 0)
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    @DisplayName("계좌번호 전체는 저장하지 않는다 (끝 세 자리만)")
    void accountNumberIsMasked() throws Exception {
        String key = newKey();
        transfer(key, "110123456123", 10_000);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT account_number_masked FROM transfer WHERE idempotency_key = ?", String.class, key))
                .isEqualTo("****123");
    }

    // =================================================================

    private ResultActions transfer(String key, String accountNumber, long amount) throws Exception {
        return mockMvc.perform(post("/mock-bank/transfers")
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(accountNumber, amount)));
    }

    /** 가짜 계좌·예금주만 쓴다 (CLAUDE.md) */
    private static String body(String accountNumber, long amount) {
        return """
                {"bankCode": "004", "accountNumber": "%s", "accountHolder": "테스트예금주", "amount": %d}
                """.formatted(accountNumber, amount);
    }

    private static String newKey() {
        return "test-" + UUID.randomUUID().toString().substring(0, 18);
    }

    private int count(String key) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM transfer WHERE idempotency_key = ?", Integer.class, key);
    }
}