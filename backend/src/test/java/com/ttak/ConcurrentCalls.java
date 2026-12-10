package com.ttak;

import com.ttak.common.exception.BusinessException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

/**
 * 동시성 테스트 도우미. 작업 n개를 "정말 동시에" 시작하고, 각 결과를 글자 하나로 돌려준다.
 *  - 성공: "OK"
 *  - BusinessException: 에러 코드 이름 (예: "SELLER_ORDER_NOT_PAID")
 *  - 그 밖의 예외: 예외 클래스 이름 (예: "DeadlockLoserDataAccessException", "CannotAcquireLockException")
 *
 * [동시에 시작하는 법] 모든 스레드가 준비(ready)될 때까지 기다렸다가, 출발 신호(start) 하나로 한꺼번에 풀어 준다.
 * 그냥 submit만 하면 앞 스레드가 끝난 뒤에 다음 스레드가 시작되어 "차례로" 실행될 수 있다.
 *
 * [스레드 수] HikariCP 기본 연결 수(10)보다 적게 쓴다. 넘으면 연결을 기다리는 시간이 섞여 결과 해석이 어려워진다.
 * [제한 시간] 하나라도 30초 안에 끝나지 않으면 실패로 본다 (잠금을 서로 기다리는 교착이면 MySQL이 50초 뒤에 끊는다).
 */
public final class ConcurrentCalls {

    public static final String OK = "OK";

    private ConcurrentCalls() {
    }

    /**
     * @param task i번째 작업 (0부터). 작업 안에서 무엇을 부를지 i로 고를 수 있다 (짝수는 판매자, 홀수는 관리자 등)
     */
    public static List<String> run(int count, IntFunction<Callable<?>> task) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        try {
            CountDownLatch ready = new CountDownLatch(count);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                Callable<?> work = task.apply(i);
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    try {
                        work.call();
                        return OK;
                    } catch (BusinessException e) {
                        return e.getErrorCode().name();
                    } catch (Exception e) {
                        return e.getClass().getSimpleName();
                    }
                }));
            }
            ready.await();
            start.countDown();

            List<String> outcomes = new ArrayList<>();
            for (Future<String> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }
}