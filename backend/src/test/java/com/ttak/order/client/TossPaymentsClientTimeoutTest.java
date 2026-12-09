package com.ttak.order.client;

import com.sun.net.httpserver.HttpServer;
import com.ttak.common.money.Money;
import com.ttak.order.domain.OrderNo;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 제한 시간이 실제로 걸려 있는지 (POL-30). requestFactory(제한 시간 설정)까지 서버와 같은 생성자로 만든다.
 *
 * [진짜 시간을 재는 이유] conventions.md 11장의 "고정된 Clock"은 업무 시각(주문 시각 등) 이야기다.
 * 여기서 확인하는 것은 "네트워크에서 실제로 300ms 만에 포기하는가"라서 진짜 시간이 필요하다.
 * 서버는 2초 뒤에 답하고, 우리는 1.5초 안에 끝났는지만 본다 (넉넉하게 잡아 느린 CI에서도 흔들리지 않게).
 */
class TossPaymentsClientTimeoutTest {

    private static final OrderNo ORDER_NO =
            OrderNo.issue(LocalDate.of(2026, 12, 7), UUID.fromString("3f2a9c0b-1d4e-4f5a-8b7c-6d5e4f3a2b1c"));

    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("[POL-30, POL-39] Toss가 응답 제한 시간 안에 답하지 않으면 기다리지 않고 '응답 없음'으로 끝난다")
    void readTimeout() throws IOException {
        // given: 2초 뒤에야 답하는 서버, 우리 제한은 300ms
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/payments/confirm", exchange -> {
            try {
                Thread.sleep(2_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        TossPaymentsClient client = new TossPaymentsClient(properties(
                "http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofMillis(300)));

        // when & then
        long start = System.nanoTime();
        assertThatThrownBy(() -> client.confirm("tgen_fake_key", ORDER_NO, Money.of(10_000)))
                .isInstanceOf(PgNoResponseException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(1_500));
    }

    @Test
    @DisplayName("[POL-39] 연결이 안 되면(서버 없음) '응답 없음'")
    void connectionRefused() throws IOException {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();   // 비어 있는 포트를 하나 얻고 바로 닫는다 → 아무도 듣지 않는 포트
        }
        TossPaymentsClient client = new TossPaymentsClient(properties(
                "http://127.0.0.1:" + closedPort, Duration.ofSeconds(1)));

        assertThatThrownBy(() -> client.confirm("tgen_fake_key", ORDER_NO, Money.of(10_000)))
                .isInstanceOf(PgNoResponseException.class);
    }

    private static TossProperties properties(String baseUrl, Duration readTimeout) {
        return new TossProperties(baseUrl, "test_sk_fake_for_ci_only", Duration.ofSeconds(1), readTimeout);
    }
}