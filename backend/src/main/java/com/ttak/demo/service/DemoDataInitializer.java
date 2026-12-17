package com.ttak.demo.service;

import com.ttak.demo.domain.DemoDataException;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 앱이 켜질 때 데모 데이터의 처음 상태를 맞춘다 (FR-AUTH-07). ttak.demo.seed.on-startup=true일 때만 (자동 테스트는 false).
 * 데모 활동(주문·정산 등)은 지우지 않는다: 로컬에서 재시작할 때마다 테스트하던 주문이 사라지지 않게. 지우는 건 매일 04:00 초기화.
 *
 * [실패해도 앱은 켠다] 데모는 보여주기용 부가 기능이다. 데모 데이터 때문에 정산 서버가 안 켜지면 안 된다.
 * 대신 ERROR 로그를 남긴다 (DB 예외는 원문 메시지 없이 예외 이름만, conventions.md 10장)
 */
@Component
@RequiredArgsConstructor
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final DemoDataService demoDataService;
    private final DemoSeedProperties seedProperties;

    @Override
    public void run(ApplicationArguments args) {
        if (!seedProperties.onStartup() || !demoDataService.enabled()) {
            return;
        }
        try {
            demoDataService.ensureBaseState();
            log.info("데모 데이터 확인 완료 (계정·기본 상품)");
        } catch (DemoDataException e) {
            log.error("데모 데이터를 만들지 못했습니다 (앱은 계속 켭니다): {}", e.getMessage());
        } catch (RuntimeException e) {
            log.error("데모 데이터를 만들지 못했습니다 (앱은 계속 켭니다): 이유={}", e.getClass().getSimpleName());
        }
    }
}