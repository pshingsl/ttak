package com.ttak.demo.batch;

import com.ttak.demo.domain.DemoDataException;
import com.ttak.demo.dto.DemoResetResult;
import com.ttak.demo.service.DemoDataService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매일 04:00 데모 데이터 초기화 (FR-AUTH-07, S-10). 배포 서버에서만 켠다 (ttak.demo.reset.enabled=true, 환경변수 DEMO_RESET_ENABLED).
 * 로컬에서 켜 두면 밤사이 테스트하던 주문이 사라지므로 기본은 꺼짐.
 * 정해진 시각 실행 자체는 ttak.batch.scheduler-enabled도 켜져 있어야 돈다 (SchedulingConfig).
 *
 * 04:00인 이유: 자동 구매 확정(00:10)·정산 확정(화 01:00, 02:00)이 끝났고, 지급(10:00~17:00)과 겹치지 않는 시각
 */
@Component
@ConditionalOnProperty(prefix = "ttak.demo.reset", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoResetScheduler {

    private static final Logger log = LoggerFactory.getLogger(DemoResetScheduler.class);

    private final DemoDataService demoDataService;

    @Scheduled(cron = "${ttak.demo.reset.cron}", zone = "Asia/Seoul")
    public void run() {
        if (!demoDataService.enabled()) {
            return;
        }
        try {
            DemoResetResult result = demoDataService.reset();
            log.info("데모 데이터 초기화 완료: 결제 {}건, 상품 {}개, 이미지 {}개 지움",
                    result.paymentCount(), result.productCount(), result.deletedImageKeys().size());
        } catch (DemoDataException e) {
            log.error("데모 데이터 초기화 실패 (아무것도 지우지 않음): {}", e.getMessage());
        } catch (RuntimeException e) {
            log.error("데모 데이터 초기화 실패 (아무것도 지우지 않음): 이유={}", e.getClass().getSimpleName());
        }
    }
}