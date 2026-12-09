package com.ttak.order.client;

import com.ttak.common.money.Money;
import com.ttak.order.domain.OrderNo;
import com.ttak.order.domain.PgPayment;
import com.ttak.order.domain.PgPaymentStatus;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Toss 클라이언트의 요청 모양과 응답 분류 (POL-39 "확실한 실패만 실패").
 * MockRestServiceServer: 네트워크로 나가지 않고, RestClient가 보내려던 요청을 가로채 정해 둔 응답을 돌려준다 (spring-test에 포함).
 */
class TossPaymentsClientTest {

    private static final String BASE_URL = "https://api.tosspayments.com";
    private static final TossProperties PROPERTIES = new TossProperties(BASE_URL, "test_sk_fake_for_ci_only",
            Duration.ofSeconds(3), Duration.ofSeconds(10));
    /** Base64("test_sk_fake_for_ci_only:") 를 미리 계산한 값. 코드와 같은 방법으로 다시 계산하지 않는다 (같이 틀리면 못 잡음) */
    private static final String EXPECTED_AUTH = "Basic dGVzdF9za19mYWtlX2Zvcl9jaV9vbmx5Og==";

    private static final OrderNo ORDER_NO =
            OrderNo.issue(LocalDate.of(2026, 12, 7), UUID.fromString("3f2a9c0b-1d4e-4f5a-8b7c-6d5e4f3a2b1c"));
    private static final String PAYMENT_KEY = "tgen_fake_payment_key_0001";

    private MockRestServiceServer server;
    private TossPaymentsClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new TossPaymentsClient(TossPaymentsClient.configure(builder, PROPERTIES).build());
    }

    @AfterEach
    void verify() {
        server.verify();   // 기대한 요청이 실제로 나갔는지
    }

    // =================================================================
    // 승인: 요청 모양과 성공
    // =================================================================

    @Test
    @DisplayName("[FR-ORD-05] 승인 요청: POST /v1/payments/confirm, Basic 인증, 멱등키 = 주문번호, 본문 3칸")
    void confirmRequestShape() {
        server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", EXPECTED_AUTH))
                .andExpect(header("Idempotency-Key", ORDER_NO.value()))
                .andExpect(content().json("""
                        {"paymentKey": "%s", "orderId": "%s", "amount": 36000}
                        """.formatted(PAYMENT_KEY, ORDER_NO.value())))
                .andRespond(withSuccess(doneBody("2026-12-07T10:00:05+09:00"), MediaType.APPLICATION_JSON));

        PgPayment payment = client.confirm(PAYMENT_KEY, ORDER_NO, Money.of(36_000));

        assertThat(payment.status()).isEqualTo(PgPaymentStatus.APPROVED);
        assertThat(payment.isApprovedFor(ORDER_NO, Money.of(36_000))).isTrue();
        assertThat(payment.approvedAt()).isEqualTo(LocalDateTime.of(2026, 12, 7, 10, 0, 5));
    }

    @Test
    @DisplayName("[POL-25] 승인 시각은 Toss 응답 값을 서울 시각으로 바꾼다 (UTC 01:00:05 → 서울 10:00:05)")
    void approvedAtConvertedToSeoul() {
        server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withSuccess(doneBody("2026-12-07T01:00:05+00:00"), MediaType.APPLICATION_JSON));

        assertThat(client.confirm(PAYMENT_KEY, ORDER_NO, Money.of(36_000)).approvedAt())
                .isEqualTo(LocalDateTime.of(2026, 12, 7, 10, 0, 5));
    }

    // =================================================================
    // 승인: 거절과 모름
    // =================================================================

    @Test
    @DisplayName("[POL-39] 4xx + 에러 코드(카드사 거절)는 확실한 실패 → PgRejectedException, 코드를 들고 있다")
    void cardRejected() {
        server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\": \"REJECT_CARD_COMPANY\", \"message\": \"카드사 거절\"}"));

        assertThatThrownBy(() -> client.confirm(PAYMENT_KEY, ORDER_NO, Money.of(36_000)))
                .isInstanceOfSatisfying(PgRejectedException.class,
                        e -> assertThat(e.getCode()).isEqualTo("REJECT_CARD_COMPANY"));
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "409, IDEMPOTENT_REQUEST_PROCESSING",   // 같은 멱등키의 앞 요청이 처리 중
            "400, ALREADY_PROCESSED_PAYMENT",       // 이미 승인됐을 수 있음
            "500, FAILED_INTERNAL_SYSTEM_PROCESSING",
            "429, TOO_MANY_REQUESTS"
    })
    @DisplayName("[POL-39] 실패라고 단정할 수 없는 응답은 결과 모름 → PgNoResponseException")
    void unknownResults(int status, String code) {
        server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withStatus(HttpStatus.valueOf(status)).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\": \"" + code + "\", \"message\": \"...\"}"));

        assertThatThrownBy(() -> client.confirm(PAYMENT_KEY, ORDER_NO, Money.of(36_000)))
                .isInstanceOf(PgNoResponseException.class);
    }

    @Test
    @DisplayName("[POL-39] 에러 본문이 JSON이 아니면(게이트웨이 HTML) 결과 모름")
    void nonJsonErrorIsUnknown() {
        server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY).contentType(MediaType.TEXT_HTML)
                        .body("<html>Bad Gateway</html>"));

        assertThatThrownBy(() -> client.confirm(PAYMENT_KEY, ORDER_NO, Money.of(36_000)))
                .isInstanceOf(PgNoResponseException.class);
    }

    @Test
    @DisplayName("[POL-39] 응답 시간 초과는 결과 모름. 예외 메시지에 paymentKey가 없다")
    void timeoutIsUnknown() {
        server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withException(new SocketTimeoutException("read timed out")));

        assertThatThrownBy(() -> client.confirm(PAYMENT_KEY, ORDER_NO, Money.of(36_000)))
                .isInstanceOf(PgNoResponseException.class)
                .hasMessageContaining(ORDER_NO.value())
                .hasMessageNotContaining(PAYMENT_KEY);
    }

    @Test
    @DisplayName("[POL-39] 성공(200)인데 꼭 있어야 할 칸이 없으면 성공으로 단정하지 않는다")
    void emptySuccessBodyIsUnknown() {
        server.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withSuccess("{\"status\": \"DONE\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.confirm(PAYMENT_KEY, ORDER_NO, Money.of(36_000)))
                .isInstanceOf(PgNoResponseException.class);
    }

    // =================================================================
    // 단건 조회 (POL-39)
    // =================================================================

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            "DONE, APPROVED",
            "IN_PROGRESS, PENDING",
            "READY, PENDING",
            "CANCELED, CLOSED",
            "EXPIRED, CLOSED",
            "SOMETHING_NEW, CLOSED"   // 모르는 새 상태는 승인으로 처리하지 않는다
    })
    @DisplayName("[POL-39] 조회한 Toss 상태를 승인·승인 전·승인 불가로 나눈다")
    void lookupStatus(String tossStatus, PgPaymentStatus expected) {
        server.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", EXPECTED_AUTH))
                .andRespond(withSuccess(body(tossStatus, null), MediaType.APPLICATION_JSON));

        Optional<PgPayment> found = client.findPayment(PAYMENT_KEY);

        assertThat(found).get().extracting(PgPayment::status).isEqualTo(expected);
    }

    @Test
    @DisplayName("[POL-39] 조회했는데 Toss에 그 결제가 없으면(404 NOT_FOUND_PAYMENT) 빈 값")
    void lookupNotFound() {
        server.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\": \"NOT_FOUND_PAYMENT\", \"message\": \"...\"}"));

        assertThat(client.findPayment(PAYMENT_KEY)).isEmpty();
    }

    @Test
    @DisplayName("[10장] 조회 응답 없음: 예외 메시지에 paymentKey가 없다 (조회 주소에는 들어 있음)")
    void lookupTimeoutHidesPaymentKey() {
        server.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY))
                .andRespond(withException(new SocketTimeoutException("read timed out")));

        assertThatThrownBy(() -> client.findPayment(PAYMENT_KEY))
                .isInstanceOf(PgNoResponseException.class)
                .hasMessageNotContaining(PAYMENT_KEY);
    }

    // =================================================================

    private static String doneBody(String approvedAt) {
        return body("DONE", approvedAt);
    }

    /** Toss 응답 모양. method, card처럼 우리가 안 쓰는 칸도 넣어서 "모르는 칸은 무시"를 같이 확인한다 */
    private static String body(String status, String approvedAt) {
        return """
                {"paymentKey": "%s", "orderId": "%s", "status": "%s", "totalAmount": 36000,
                 "approvedAt": %s, "method": "카드", "card": {"number": "1234****"}}
                """.formatted(PAYMENT_KEY, ORDER_NO.value(), status,
                approvedAt == null ? "null" : "\"" + approvedAt + "\"");
    }
}