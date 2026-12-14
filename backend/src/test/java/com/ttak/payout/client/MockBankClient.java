package com.ttak.payout.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.ConnectException;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;

/**
 * 모의 은행 호출 (api.md 3.10, POL-19, POL-20, POL-30).
 *
 * [송금 응답 분류] (#12 12-2 결정)
 *   200 SUCCEEDED + 거래 ID          → SUCCEEDED
 *   400 FAILED + 코드                → FAILED
 *   422 (우리 요청이 잘못됨)           → FAILED(INVALID_REQUEST) + ERROR 로그. 다시 보내도 같은 버그로 또 거절된다
 *   503 MAINTENANCE                 → DEFERRED(MAINTENANCE)
 *   연결이 안 됨(거부, 연결 시간 초과)   → DEFERRED(CONNECTION_FAILED). 요청이 은행에 닿지 않은 것이 확실하다
 *   그 밖 (응답 시간 초과, 5xx, 모르는 상태 코드, 본문을 못 읽음) → UNKNOWN. 보냈는지 모르니 다음 실행에 조회
 * 원칙은 Toss 클라이언트와 같다: "확실할 때만" 성공·실패. 실패로 잘못 보면 돈이 두 번 나갈 수 있고, 모름으로 잘못 보면 조회만 한 번 더 한다.
 *
 * [조회 응답 분류]
 *   200 SUCCEEDED → SUCCEEDED, 400 FAILED → FAILED, 404 NOT_FOUND(본문으로 확인) → FAILED(NOT_FOUND)
 *   그 밖 전부 → UNKNOWN (시도는 그대로, 다음 실행에서 다시 조회). 404라도 본문이 NOT_FOUND가 아니면(주소 오타 등) 모름
 *
 * [로그] 멱등 키와 결과·코드만 남긴다. 계좌번호, 예금주, 금액은 남기지 않는다 (conventions.md 10장).
 */
@Component
public class MockBankClient implements BankClient {

    private static final Logger log = LoggerFactory.getLogger(MockBankClient.class);

    private static final String SUCCEEDED = "SUCCEEDED";
    private static final String FAILED = "FAILED";
    private static final int MAX_CODE_LENGTH = 30;   // payout_attempt.bank_response_code VARCHAR(30)

    private final RestClient restClient;

    /** 서버에서 쓰는 생성자: 제한 시간을 건 JDK HttpClient로 만든다 */
    @Autowired
    public MockBankClient(BankProperties properties) {
        this(configure(RestClient.builder().requestFactory(requestFactory(properties)), properties).build());
    }

    /** 테스트용: MockRestServiceServer에 묶은 RestClient를 넣는다 */
    MockBankClient(RestClient restClient) {
        this.restClient = restClient;
    }

    static RestClient.Builder configure(RestClient.Builder builder, BankProperties properties) {
        return builder.baseUrl(properties.baseUrl());
    }

    /** 제한 시간 (POL-30: 연결 3초, 응답 10초). TossPaymentsClient와 같은 방식 */
    static ClientHttpRequestFactory requestFactory(BankProperties properties) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(properties.readTimeout());
        return factory;
    }

    // =================================================================
    // 송금
    // =================================================================

    @Override
    public BankResult transfer(BankTransferRequest request) {
        String key = request.idempotencyKey();
        try {
            BankResult result = restClient.post()
                    .uri("/mock-bank/transfers")
                    .header("Idempotency-Key", key)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new MockBankBody.TransferBody(request.bankCode(), request.accountNumber().value(),
                            request.accountHolder(), request.amount().value()))
                    .exchange((req, response) -> classifyTransfer(response.getStatusCode().value(), readBody(response), key));
            log.info("은행 송금 key={} 결과={} code={}", key, result.outcome(), result.code());
            return result;
        } catch (RestClientException e) {
            if (isConnectFailure(e)) {
                log.warn("은행 송금 key={} 연결 실패 ({}), 다음 실행에 다시 보냄", key, e.getClass().getSimpleName());
                return BankResult.deferred(BankResult.CONNECTION_FAILED);
            }
            log.warn("은행 송금 key={} 응답 없음 ({}), 다음 실행에 조회", key, e.getClass().getSimpleName());
            return BankResult.unknown();
        }
    }

    static BankResult classifyTransfer(int status, MockBankBody.ResultBody body, String key) {
        String result = body == null ? null : body.result();
        if (status == 200 && SUCCEEDED.equals(result) && hasText(body.bankTransactionId())) {
            return BankResult.succeeded(body.bankTransactionId());
        }
        if (status == 400 && FAILED.equals(result) && hasText(body.code())) {
            return BankResult.failed(trim(body.code()));
        }
        if (status == 422) {
            // 우리 쪽 버그(헤더 빠짐, 금액 0 등). 은행은 처리하지 않았다. 운영자가 바로 알아야 한다
            log.error("은행 송금 key={} 잘못된 요청(422) code={} — 요청 만드는 코드를 확인", key,
                    body == null ? null : body.code());
            return BankResult.failed(BankResult.INVALID_REQUEST);
        }
        if (status == 503 && BankResult.MAINTENANCE.equals(result)) {
            return BankResult.deferred(BankResult.MAINTENANCE);
        }
        log.warn("은행 송금 key={} 결과 모름: status={}, result={}", key, status, result);
        return BankResult.unknown();
    }

    // =================================================================
    // 결과 조회
    // =================================================================

    @Override
    public BankResult lookUp(String idempotencyKey) {
        try {
            BankResult result = restClient.get()
                    .uri("/mock-bank/transfers/{key}", idempotencyKey)
                    .exchange((req, response) -> classifyLookUp(response.getStatusCode().value(), readBody(response), idempotencyKey));
            log.info("은행 조회 key={} 결과={} code={}", idempotencyKey, result.outcome(), result.code());
            return result;
        } catch (RestClientException e) {
            log.warn("은행 조회 key={} 실패 ({}), 다음 실행에 다시 조회", idempotencyKey, e.getClass().getSimpleName());
            return BankResult.unknown();
        }
    }

    static BankResult classifyLookUp(int status, MockBankBody.ResultBody body, String key) {
        String result = body == null ? null : body.result();
        if (status == 200 && SUCCEEDED.equals(result) && hasText(body.bankTransactionId())) {
            return BankResult.succeeded(body.bankTransactionId());
        }
        if (status == 400 && FAILED.equals(result) && hasText(body.code())) {
            return BankResult.failed(trim(body.code()));
        }
        if (status == 404 && BankResult.NOT_FOUND.equals(result)) {
            // 모의 은행은 받은 요청을 바로 기록한다. 기록이 없으면 은행에 닿지 않은 것 → 명확한 실패 (POL-20)
            return BankResult.failed(BankResult.NOT_FOUND);
        }
        log.warn("은행 조회 key={} 결과 모름: status={}, result={}", key, status, result);
        return BankResult.unknown();
    }

    // =================================================================

    /** 본문. JSON이 아니면(게이트웨이 HTML 등) null → 분류에서 "모름"으로 간다 */
    private static MockBankBody.ResultBody readBody(RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse response) {
        try {
            return response.bodyTo(MockBankBody.ResultBody.class);
        } catch (RestClientException e) {
            return null;
        }
    }

    /**
     * 연결 자체가 안 됐는지 (요청이 은행에 닿지 않음이 확실한 경우만).
     * JDK HttpClient는 연결 거부를 ConnectException, 연결 시간 초과를 HttpConnectTimeoutException으로 알린다.
     * 응답 시간 초과(HttpTimeoutException)는 여기 해당하지 않는다: 요청은 이미 보냈을 수 있다
     */
    static boolean isConnectFailure(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConnectException || t instanceof HttpConnectTimeoutException) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String trim(String code) {
        return code.length() > MAX_CODE_LENGTH ? code.substring(0, MAX_CODE_LENGTH) : code;
    }
}