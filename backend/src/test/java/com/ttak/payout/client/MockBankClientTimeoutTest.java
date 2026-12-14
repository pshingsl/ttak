package com.ttak.payout.client;

import com.sun.net.httpserver.HttpServer;
import com.ttak.common.money.Money;
import com.ttak.seller.domain.AccountNumber;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 진짜 네트워크에서 제한 시간과 연결 실패가 어떻게 분류되는지 (POL-30, #12 12-2 결정).
 * 서버와 같은 생성자(제한 시간 설정 포함)로 만든다. TossPaymentsClientTimeoutTest와 같은 방식
 *  - 응답이 늦음(모의 은행 888과 같은 상황) → UNKNOWN: 은행은 받았을 수 있다
 *  - 아무도 듣지 않는 포트 → DEFERRED(CONNECTION_FAILED): 은행에 닿지 않았다
 */
class MockBankClientTimeoutTest {

    private static final BankTransferRequest REQUEST = new BankTransferRequest("100-1", "004",
            new AccountNumber("110123456888"), "테스트예금주", Money.of(10_000));

    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("[POL-20, T-62] 응답 제한 시간 안에 답이 없으면 기다리지 않고 UNKNOWN (다음 실행에 조회)")
    void readTimeoutIsUnknown() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/mock-bank/transfers", exchange -> {
            try {
                Thread.sleep(2_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        MockBankClient client = new MockBankClient(properties("http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofMillis(300)));

        long start = System.nanoTime();
        BankResult result = client.transfer(REQUEST);

        assertThat(result.outcome()).isEqualTo(BankResult.Outcome.UNKNOWN);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(1_500));
    }

    @Test
    @DisplayName("[#12 12-2 결정] 연결이 안 되면(서버 없음) DEFERRED(CONNECTION_FAILED)")
    void connectionRefusedIsDeferred() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();   // 비어 있는 포트를 얻고 바로 닫는다 → 아무도 듣지 않음
        }
        MockBankClient client = new MockBankClient(properties("http://127.0.0.1:" + closedPort, Duration.ofSeconds(1)));

        BankResult result = client.transfer(REQUEST);

        assertThat(result.outcome()).isEqualTo(BankResult.Outcome.DEFERRED);
        assertThat(result.code()).isEqualTo(BankResult.CONNECTION_FAILED);
    }

    private static BankProperties properties(String baseUrl, Duration readTimeout) {
        return new BankProperties(baseUrl, Duration.ofSeconds(1), readTimeout, Duration.ofMinutes(5));
    }
}