package com.ttak.mockbank.transfer.service;

import com.ttak.mockbank.MockBankTest;
import com.ttak.mockbank.transfer.domain.Transfer;
import com.ttak.mockbank.transfer.dto.TransferRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 같은 멱등 키 송금이 동시에 여러 번 와도 한 번만 처리하고, 모두 같은 결과를 받는다 (POL-20, #12 12-6).
 * 정산 서버는 지급을 잠가서 같은 키를 동시에 보내지 않지만, 은행 쪽 멱등도 따로 지켜져야 한다 (둘 중 하나가 뚫려도 중복 송금 0건)
 */
@MockBankTest
class TransferServiceConcurrencyTest {

    private static final int THREADS = 5;

    @Autowired private TransferService transferService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("[POL-20, 12-6] 같은 키 동시 5번: 기록 1건, 다섯 요청 모두 같은 거래 ID (저장 경쟁에서 진 요청도 빈 값·오류 없음)")
    void sameKeyAtOnce() throws Exception {
        String key = "mbc-" + UUID.randomUUID();
        TransferRequest request = new TransferRequest("004", "110123456123", "테스트예금주", 10_000);

        List<TransferService.Handled> results = runAtOnce(() -> transferService.transfer(key, request));

        assertThat(results).allSatisfy(handled -> {
            assertThat(handled.maintenance()).isFalse();
            assertThat(handled.transfer()).isPresent();
        });
        assertThat(results).extracting(handled -> handled.transfer().map(Transfer::getBankTransactionId).orElseThrow())
                .containsOnly(results.get(0).transfer().orElseThrow().getBankTransactionId());
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM transfer WHERE idempotency_key = ?",
                Integer.class, key)).isEqualTo(1);
    }

    /** 작업을 스레드 THREADS개에서 출발 신호 하나로 동시에 시작한다 (backend ConcurrentCalls와 같은 방법) */
    private static List<TransferService.Handled> runAtOnce(java.util.concurrent.Callable<TransferService.Handled> work)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        try {
            CountDownLatch ready = new CountDownLatch(THREADS);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<TransferService.Handled>> futures = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return work.call();
                }));
            }
            ready.await();
            start.countDown();
            List<TransferService.Handled> results = new ArrayList<>();
            for (Future<TransferService.Handled> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));   // 예외가 나면 여기서 테스트 실패
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}