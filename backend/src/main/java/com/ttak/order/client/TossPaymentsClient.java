package com.ttak.order.client;

import com.ttak.common.money.Money;
import com.ttak.common.time.ClockConfig;
import com.ttak.order.domain.OrderNo;
import com.ttak.order.domain.PgPayment;
import com.ttak.order.domain.PgPaymentStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;

/**
 * Toss Payments 호출 (POL-30, POL-39, S-01). 승인과 단건 조회.
 *
 * [응답 분류] Toss가 "확실히 실패"라고 할 때만 PgRejectedException. 나머지는 모두 PgNoResponseException(모름).
 *   2xx                                    → 성공 (본문을 못 읽으면 모름)
 *   4xx + 에러 코드                          → 거절. 단 RESULT_UNKNOWN_CODES, 408, 429는 모름
 *   5xx, 시간 초과, 연결 실패, 본문을 못 읽음   → 모름
 * 이유: 실패로 잘못 보면 "돈은 나갔는데 주문은 실패"가 되고, 모름으로 잘못 보면 "다시 조회"만 하면 된다.
 *
 * [인증] Basic 인증: "시크릿키:"를 Base64로 (Toss 규칙: 비밀번호 칸 없이 콜론만)
 *
 * [로그] 주문번호와 Toss 에러 코드만 남긴다. paymentKey, 시크릿 키, Toss 원본 메시지는 남기지 않는다 (conventions.md 10장).
 *        HTTP 클라이언트 상세 로그(L-4)는 켜지 않는다: 요청 헤더에 시크릿 키가 있다.
 */
@Component
public class TossPaymentsClient implements PgClient {

    private static final Logger log = LoggerFactory.getLogger(TossPaymentsClient.class);

    /** 4xx지만 "실패"라고 단정할 수 없는 코드 (클래스 주석 [응답 분류]) */
    private static final Set<String> RESULT_UNKNOWN_CODES = Set.of(
            "IDEMPOTENT_REQUEST_PROCESSING",   // 같은 멱등키의 앞 요청이 아직 처리 중 (409)
            "ALREADY_PROCESSED_PAYMENT");      // 이미 처리됨 = 이미 승인됐을 수 있음

    private static final String NOT_FOUND_PAYMENT = "NOT_FOUND_PAYMENT";   // 단건 조회: 그런 결제 없음
    private static final int MAX_CODE_LENGTH = 100;                          // payment.failure_code VARCHAR(100)

    private final RestClient restClient;

    /** 서버에서 쓰는 생성자: 제한 시간을 건 JDK HttpClient로 만든다 */
    @Autowired
    public TossPaymentsClient(TossProperties properties) {
        this(configure(RestClient.builder().requestFactory(requestFactory(properties)), properties).build());
    }

    /** 테스트용: MockRestServiceServer에 묶은 RestClient를 넣는다 */
    TossPaymentsClient(RestClient restClient) {
        this.restClient = restClient;
    }

    /** 주소와 인증 헤더. 요청을 보내는 부품(requestFactory)은 건드리지 않는다 (테스트가 가짜 부품을 끼울 수 있게) */
    static RestClient.Builder configure(RestClient.Builder builder, TossProperties properties) {
        return builder
                .baseUrl(properties.baseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, basicAuth(properties.secretKey()));
    }

    /**
     * 제한 시간 (POL-30).
     * connectTimeout: 연결을 맺기까지. readTimeout: 요청을 보낸 뒤 응답이 오기까지 (요청마다 적용)
     */
    static ClientHttpRequestFactory requestFactory(TossProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(properties.readTimeout());
        return factory;
    }

    private static String basicAuth(String secretKey) {
        return "Basic " + Base64.getEncoder().encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));
    }

    // =================================================================
    // 승인
    // =================================================================

    @Override
    public PgPayment confirm(String paymentKey, OrderNo orderNo, Money amount) {
        String label = "승인 orderNo=" + orderNo.value();
        try {
            return restClient.post()
                    .uri("/v1/payments/confirm")
                    // 같은 주문번호로 두 번 보내면 Toss가 처음 결과를 돌려준다 (15일 유효). 주문번호는 결제마다 하나라 키로 알맞다
                    .header("Idempotency-Key", orderNo.value())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new TossConfirmRequest(paymentKey, orderNo.value(), amount.value()))
                    .exchange((request, response) -> {
                        if (response.getStatusCode().is2xxSuccessful()) {
                            return toPgPayment(response.bodyTo(TossPaymentResponse.class), label);
                        }
                        throw rejectedOrUnknown(response.getStatusCode(), readError(response), label);
                    });
        } catch (RestClientException e) {
            // 연결 실패, 응답 시간 초과, 본문을 읽다 끊김. 원인 예외는 넘기지 않는다 (PgNoResponseException 주석)
            log.warn("Toss {} 응답 없음 ({})", label, e.getClass().getSimpleName());
            throw new PgNoResponseException("Toss " + label + " 응답 없음");
        }
    }

    // =================================================================
    // 단건 조회 (POL-39)
    // =================================================================

    @Override
    public Optional<PgPayment> findPayment(String paymentKey) {
        String label = "결제 조회";   // paymentKey는 로그에 넣지 않는다
        try {
            return restClient.get()
                    .uri("/v1/payments/{paymentKey}", paymentKey)   // {}: 값이 주소에 들어갈 때 안전하게 바꿔 준다 (/ 같은 글자)
                    .exchange((request, response) -> {
                        if (response.getStatusCode().is2xxSuccessful()) {
                            return Optional.of(toPgPayment(response.bodyTo(TossPaymentResponse.class), label));
                        }
                        TossErrorResponse error = readError(response);
                        if (response.getStatusCode().value() == 404 && error != null
                                && NOT_FOUND_PAYMENT.equals(error.code())) {
                            return Optional.<PgPayment>empty();
                        }
                        throw rejectedOrUnknown(response.getStatusCode(), error, label);
                    });
        } catch (RestClientException e) {
            log.warn("Toss {} 응답 없음 ({})", label, e.getClass().getSimpleName());
            throw new PgNoResponseException("Toss " + label + " 응답 없음");
        }
    }

    // =================================================================
    // 응답 해석
    // =================================================================

    /** 에러 본문. JSON이 아니면(게이트웨이 HTML 등) null → 결과 모름으로 간다 */
    private static TossErrorResponse readError(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response) {
        try {
            return response.bodyTo(TossErrorResponse.class);
        } catch (RestClientException e) {
            return null;   // 버리는 것이 아니라 "코드 없음"으로 처리한다 (rejectedOrUnknown이 모름으로 분류)
        }
    }

    private static RuntimeException rejectedOrUnknown(HttpStatusCode status, TossErrorResponse error, String label) {
        String code = error == null ? null : error.code();
        int value = status.value();
        boolean definitelyRejected = status.is4xxClientError()
                && code != null
                && value != 408 && value != 429
                && !RESULT_UNKNOWN_CODES.contains(code);

        if (!definitelyRejected) {
            log.warn("Toss {} 결과 모름: status={}, code={}", label, value, code);
            return new PgNoResponseException("Toss " + label + " 결과 모름: status=" + value);
        }
        if (value == 401 || value == 403) {
            // 구매자 잘못이 아니라 우리 키 설정 문제다. 운영자가 바로 알아야 한다
            log.error("Toss {} 인증 실패: status={}, code={} (TOSS_SECRET_KEY 확인)", label, value, code);
        } else {
            log.info("Toss {} 거절: code={}", label, code);
        }
        String savedCode = code.length() > MAX_CODE_LENGTH ? code.substring(0, MAX_CODE_LENGTH) : code;
        return new PgRejectedException(savedCode, "Toss " + label + " 거절: code=" + savedCode);
    }

    /** 2xx 본문 → PgPayment. 꼭 있어야 할 칸이 없거나 시각을 못 읽으면 "모름" (성공이라고 단정하지 않는다) */
    private static PgPayment toPgPayment(TossPaymentResponse body, String label) {
        if (body == null || body.paymentKey() == null || body.orderId() == null
                || body.status() == null || body.totalAmount() == null) {
            log.warn("Toss {} 성공 응답의 본문이 비어 있음", label);
            throw new PgNoResponseException("Toss " + label + " 응답 본문 이상");
        }
        return new PgPayment(body.paymentKey(), body.orderId(), toStatus(body.status()),
                Money.of(body.totalAmount()), toSeoulTime(body.approvedAt(), label));
    }

    /** Toss 상태 → 우리 판단용 세 가지. 모르는 새 상태는 CLOSED: 승인으로 처리하지 않는 쪽이 안전하다 */
    static PgPaymentStatus toStatus(String tossStatus) {
        return switch (tossStatus) {
            case "DONE" -> PgPaymentStatus.APPROVED;
            case "READY", "IN_PROGRESS", "WAITING_FOR_DEPOSIT" -> PgPaymentStatus.PENDING;
            default -> PgPaymentStatus.CLOSED;   // CANCELED, PARTIAL_CANCELED, ABORTED, EXPIRED, 모르는 값
        };
    }

    /** "2026-12-07T10:00:05+09:00" → 서울 시각 LocalDateTime (POL-13). 우리 DB는 서울 시각 DATETIME */
    private static LocalDateTime toSeoulTime(String isoOffsetDateTime, String label) {
        if (isoOffsetDateTime == null) {
            return null;
        }
        try {
            return OffsetDateTime.parse(isoOffsetDateTime).atZoneSameInstant(ClockConfig.SEOUL).toLocalDateTime();
        } catch (DateTimeParseException e) {
            log.warn("Toss {} 승인 시각 형식을 읽지 못함", label);
            throw new PgNoResponseException("Toss " + label + " 승인 시각 형식 이상");
        }
    }
}