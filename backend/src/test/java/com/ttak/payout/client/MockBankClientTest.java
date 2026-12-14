package com.ttak.payout.client;

import com.ttak.common.money.Money;
import com.ttak.seller.domain.AccountNumber;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.SocketTimeoutException;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

/**
 * 모의 은행 클라이언트의 요청 모양과 응답 분류 (api.md 3.10, POL-20, #12 12-2 결정).
 * 핵심: 확실할 때만 성공·실패. 연결이 안 된 것만 DEFERRED. 나머지 애매한 경우는 모두 UNKNOWN(다음에 조회).
 * MockRestServiceServer로 네트워크 없이 정해 둔 응답을 돌려준다. 진짜 시간 초과·연결 실패는 MockBankClientTimeoutTest
 */
class MockBankClientTest {

    private static final String BASE_URL = "http://mock-bank.test";
    private static final BankProperties PROPERTIES = new BankProperties(BASE_URL,
            Duration.ofSeconds(3), Duration.ofSeconds(10), Duration.ofMinutes(5));
    private static final String KEY = "100-1";
    /** 가짜 계좌번호·예금주 (CLAUDE.md) */
    private static final BankTransferRequest REQUEST = new BankTransferRequest(KEY, "004",
            new AccountNumber("110123456123"), "테스트예금주", Money.of(88_000));

    private MockRestServiceServer server;
    private MockBankClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new MockBankClient(MockBankClient.configure(builder, PROPERTIES).build());
    }

    @AfterEach
    void verify() {
        server.verify();
    }

    // =================================================================
    // 송금
    // =================================================================

    @Test
    @DisplayName("[api.md 3.10] 송금 요청: POST /mock-bank/transfers, Idempotency-Key = 지급ID-시도번호, 본문 4칸(계좌번호 원문)")
    void transferRequestShape() {
        server.expect(requestTo(BASE_URL + "/mock-bank/transfers"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Idempotency-Key", KEY))
                .andExpect(content().json("""
                        {"bankCode": "004", "accountNumber": "110123456123", "accountHolder": "테스트예금주", "amount": 88000}
                        """))
                .andRespond(json(HttpStatus.OK, """
                        {"result": "SUCCEEDED", "bankTransactionId": "MB-1"}"""));

        BankResult result = client.transfer(REQUEST);

        assertThat(result.outcome()).isEqualTo(BankResult.Outcome.SUCCEEDED);
        assertThat(result.bankTransactionId()).isEqualTo("MB-1");
    }

    @ParameterizedTest(name = "[{index}] {0} {1} → {2} {3}")
    @DisplayName("[#12 12-2 결정] 송금 응답 분류")
    @CsvSource(delimiter = '|', value = {
            // 상태 | 본문                                                  | 결과      | 코드
            "400 | {\"result\":\"FAILED\",\"code\":\"INVALID_ACCOUNT\"}        | FAILED    | INVALID_ACCOUNT",
            "422 | {\"result\":\"INVALID_REQUEST\",\"code\":\"X\"}              | FAILED    | INVALID_REQUEST",
            "503 | {\"result\":\"MAINTENANCE\"}                                | DEFERRED  | MAINTENANCE",
            "503 | <html>gateway</html>                                        | UNKNOWN   | ''",
            "500 | {\"result\":\"ERROR\"}                                      | UNKNOWN   | ''",
            "200 | {\"result\":\"SUCCEEDED\"}                                  | UNKNOWN   | ''",
            "200 | <html>ok</html>                                             | UNKNOWN   | ''",
            "400 | {\"result\":\"FAILED\"}                                     | UNKNOWN   | ''",
            "404 | {\"result\":\"NOT_FOUND\"}                                  | UNKNOWN   | ''",
    })
    void transferClassification(int status, String body, BankResult.Outcome outcome, String code) {
        server.expect(requestTo(BASE_URL + "/mock-bank/transfers"))
                .andRespond(json(HttpStatus.valueOf(status), body));

        BankResult result = client.transfer(REQUEST);

        assertThat(result.outcome()).isEqualTo(outcome);
        assertThat(result.code()).isEqualTo(code.isEmpty() ? null : code);
    }

    @Test
    @DisplayName("[POL-20] 응답을 읽는 중 끊기면(소켓 시간 초과) UNKNOWN: 보냈을 수 있으니 다음에 조회")
    void transferIoErrorIsUnknown() {
        server.expect(requestTo(BASE_URL + "/mock-bank/transfers"))
                .andRespond(withException(new SocketTimeoutException("read timed out")));

        assertThat(client.transfer(REQUEST).outcome()).isEqualTo(BankResult.Outcome.UNKNOWN);
    }

    @Test
    @DisplayName("[#12 12-2 결정] 연결 자체가 안 되면(ConnectException) DEFERRED(CONNECTION_FAILED): 은행에 닿지 않은 것이 확실")
    void transferConnectFailureIsDeferred() {
        server.expect(requestTo(BASE_URL + "/mock-bank/transfers"))
                .andRespond(withException(new java.net.ConnectException("Connection refused")));

        BankResult result = client.transfer(REQUEST);

        assertThat(result.outcome()).isEqualTo(BankResult.Outcome.DEFERRED);
        assertThat(result.code()).isEqualTo(BankResult.CONNECTION_FAILED);
    }

    // =================================================================
    // 조회
    // =================================================================

    @ParameterizedTest(name = "[{index}] {0} {1} → {2} {3}")
    @DisplayName("[POL-20, T-63] 조회 응답 분류: 기록 없음(본문 NOT_FOUND)만 실패, 그 밖 애매하면 모름")
    @CsvSource(delimiter = '|', value = {
            "200 | {\"result\":\"SUCCEEDED\",\"bankTransactionId\":\"MB-9\"}   | SUCCEEDED | ''",
            "400 | {\"result\":\"FAILED\",\"code\":\"INVALID_ACCOUNT\"}        | FAILED    | INVALID_ACCOUNT",
            "404 | {\"result\":\"NOT_FOUND\"}                                  | FAILED    | NOT_FOUND",
            "404 | <html>not found</html>                                      | UNKNOWN   | ''",
            "503 | {\"result\":\"MAINTENANCE\"}                                | UNKNOWN   | ''",
            "500 | {\"result\":\"ERROR\"}                                      | UNKNOWN   | ''",
    })
    void lookUpClassification(int status, String body, BankResult.Outcome outcome, String code) {
        server.expect(requestTo(BASE_URL + "/mock-bank/transfers/" + KEY))
                .andExpect(method(HttpMethod.GET))
                .andRespond(json(HttpStatus.valueOf(status), body));

        BankResult result = client.lookUp(KEY);

        assertThat(result.outcome()).isEqualTo(outcome);
        assertThat(result.code()).isEqualTo(code.isEmpty() ? null : code);
    }

    @Test
    @DisplayName("[POL-20] 조회 중 연결이 안 돼도 UNKNOWN (조회는 새 송금이 아니라 DEFERRED가 없다)")
    void lookUpConnectFailureIsUnknown() {
        server.expect(requestTo(BASE_URL + "/mock-bank/transfers/" + KEY))
                .andRespond(withException(new java.net.ConnectException("Connection refused")));

        assertThat(client.lookUp(KEY).outcome()).isEqualTo(BankResult.Outcome.UNKNOWN);
    }

    @Test
    @DisplayName("[conventions 10장] 송금 요청 객체를 로그에 찍어도 계좌번호 원문·예금주가 나오지 않는다")
    void requestToStringHidesAccount() {
        assertThat(REQUEST.toString()).doesNotContain("110123456123").doesNotContain("테스트예금주");
    }

    private static org.springframework.test.web.client.ResponseCreator json(HttpStatus status, String body) {
        MediaType type = body.startsWith("{") ? MediaType.APPLICATION_JSON : MediaType.TEXT_HTML;
        return withStatus(status).contentType(type).body(body);
    }
}