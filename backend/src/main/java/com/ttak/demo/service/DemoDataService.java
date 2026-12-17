package com.ttak.demo.service;

import com.ttak.common.demo.DemoProperties;
import com.ttak.demo.domain.DemoBaseProduct;
import com.ttak.demo.domain.DemoCatalog;
import com.ttak.demo.domain.DemoDataException;
import com.ttak.demo.dto.DemoResetResult;
import com.ttak.product.storage.ImageStorage;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 데모 데이터 (FR-AUTH-07, S-10, #13 결정: SQL 파일 대신 앱이 만들고 되돌린다).
 *
 * [SQL 파일이 아니라 앱 코드인 이유]
 *  - 데모 판매자 계좌번호는 그 서버의 키로 암호화해야 한다. 키가 서버마다 달라 SQL 파일에 암호문을 고정할 수 없다
 *  - 기본 상품의 대표 이미지는 DB가 아니라 디스크 파일이다
 *  - 비밀번호 해시·암호문이 Git에 들어가지 않고, 자동 테스트로 "만들고 → 로그인되고 → 되돌려지는지"를 확인할 수 있다
 *
 * [순서] 이미지 파일 저장(트랜잭션 밖) → DB(트랜잭션 하나) → 지운 이미지 파일 삭제(커밋 뒤)
 * 파일은 롤백되지 않으므로, DB가 실패해도 남아서 문제없는 일(기본 이미지 저장)은 먼저, 되돌릴 수 없는 일(삭제)은 나중에 한다
 */
@Service
@RequiredArgsConstructor
public class DemoDataService {

    private static final Logger log = LoggerFactory.getLogger(DemoDataService.class);

    private final DemoDataWriter writer;
    private final ImageStorage imageStorage;
    private final DemoProperties demoProperties;
    private final DemoSeedProperties seedProperties;
    private final Clock clock;

    /** 데모 계정 설정이 있는가 (ttak.demo.login-ids를 비우면 데모 기능이 모두 꺼짐) */
    public boolean enabled() {
        return !demoProperties.loginIds().isEmpty();
    }

    /** 처음 상태를 맞춘다. 데모 활동(주문 등)은 남긴다 (앱이 켜질 때) */
    public void ensureBaseState() {
        checkSettings();
        writer.ensureBaseState(saveBaseImages(), LocalDateTime.now(clock));
    }

    /** 데모 활동을 지우고 처음 상태로 (매일 04:00, ERD 0장) */
    public DemoResetResult reset() {
        checkSettings();
        DemoResetResult result = writer.reset(saveBaseImages(), LocalDateTime.now(clock));
        for (String key : result.deletedImageKeys()) {
            try {
                imageStorage.delete(key);
            } catch (RuntimeException e) {
                // DB 행은 이미 지워져 이 파일은 내려가지 않는다 (ImageFileController가 DB를 먼저 봄). 남은 파일은 P3 정리 배치
                log.warn("데모 이미지 파일을 지우지 못했습니다: {}, 이유={}", key, e.getClass().getSimpleName());
            }
        }
        return result;
    }

    // =================================================================

    /** 설정이 서로 맞는지. 틀리면 데모 작업만 멈춘다 (앱은 계속) */
    private void checkSettings() {
        boolean sellerListed = demoProperties.loginIds().stream()
                .anyMatch(id -> id.equalsIgnoreCase(seedProperties.sellerLoginId()));
        if (!sellerListed) {
            throw new DemoDataException("ttak.demo.seed.seller-login-id가 ttak.demo.login-ids 안에 없습니다");
        }
        if (demoProperties.protectedProductIds().size() != DemoCatalog.BASE_PRODUCT_COUNT) {
            throw new DemoDataException("ttak.demo.protected-product-ids는 " + DemoCatalog.BASE_PRODUCT_COUNT + "개여야 합니다");
        }
        if (seedProperties.password() == null || seedProperties.password().length() < 8) {
            throw new DemoDataException("ttak.demo.seed.password는 8자 이상이어야 합니다");
        }
    }

    /** 기본 이미지 파일을 저장한다 (이미 있으면 그대로). 저장 경로 → 파일 크기 */
    private Map<String, Integer> saveBaseImages() {
        Map<String, Integer> sizes = new LinkedHashMap<>();
        for (DemoBaseProduct product : DemoCatalog.baseProducts(demoProperties.protectedProductIds())) {
            byte[] png = DemoImages.png(product.rgb());
            if (imageStorage.load(product.imageKey()).isEmpty()) {
                imageStorage.save(product.imageKey(), png);
            }
            sizes.put(product.imageKey(), png.length);
        }
        return sizes;
    }
}