package com.ttak.product.service;

import com.ttak.IntegrationTest;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.service.SignupService;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.product.dto.ProductCreateRequest;
import com.ttak.seller.dto.SellerApplicationRequest;
import com.ttak.seller.service.SellerApplicationService;
import com.ttak.seller.service.SellerReviewService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 이미지 연결이 실패하면 먼저 저장한 상품까지 정말 되돌려지는지 (8-3 핵심).
 *
 * [@Transactional이 없는 이유] (7-3 약점 2, 7-4 동시 검토 테스트와 같은 방식)
 * 테스트에 @Transactional이 있으면 서비스는 테스트 트랜잭션에 합쳐져서, 서비스가 실패해도
 * 테스트가 끝나기 전까지 방금 넣은 상품이 같은 트랜잭션 안에서 그대로 보인다. 그러면 롤백을 확인할 수 없다.
 * 여기서는 서비스가 자기 트랜잭션을 진짜로 시작하고 끝내서, 실패하면 DB에서 진짜로 사라진다.
 * 대신 만든 데이터를 @AfterEach에서 직접 지운다.
 */
@IntegrationTest
class ProductCreateRollbackTest {

    private static final String MEMBER_LOGIN_ID = "rollbackseller01";
    private static final String OTHER_LOGIN_ID = "rollbackseller02";
    private static final String ADMIN_LOGIN_ID = "rollbackadmin01";

    @Autowired private ProductService productService;
    @Autowired private SignupService signupService;
    @Autowired private SellerApplicationService sellerApplicationService;
    @Autowired private SellerReviewService sellerReviewService;
    @Autowired private AdminMapper adminMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        for (String loginId : new String[]{MEMBER_LOGIN_ID, OTHER_LOGIN_ID}) {
            // 외래 키 순서: 이미지 → 상품 → 계좌 → 판매자 → 회원
            jdbcTemplate.update("""
                    DELETE pi FROM product_image pi JOIN seller s ON s.seller_id = pi.seller_id
                    JOIN member m ON m.member_id = s.member_id WHERE m.login_id = ?""", loginId);
            jdbcTemplate.update("""
                    DELETE p FROM product p JOIN seller s ON s.seller_id = p.seller_id
                    JOIN member m ON m.member_id = s.member_id WHERE m.login_id = ?""", loginId);
            jdbcTemplate.update("""
                    DELETE sa FROM seller_account sa JOIN seller s ON s.seller_id = sa.seller_id
                    JOIN member m ON m.member_id = s.member_id WHERE m.login_id = ?""", loginId);
        }
        jdbcTemplate.update("DELETE l FROM admin_audit_log l JOIN admin a ON a.admin_id = l.admin_id WHERE a.login_id = ?",
                ADMIN_LOGIN_ID);
        jdbcTemplate.update("DELETE s FROM seller s JOIN member m ON m.member_id = s.member_id WHERE m.login_id IN (?, ?)",
                MEMBER_LOGIN_ID, OTHER_LOGIN_ID);
        jdbcTemplate.update("DELETE FROM member WHERE login_id IN (?, ?)", MEMBER_LOGIN_ID, OTHER_LOGIN_ID);
        jdbcTemplate.update("DELETE FROM admin WHERE login_id = ?", ADMIN_LOGIN_ID);
    }

    @Test
    @DisplayName("[E-04, 8-3] 남의 이미지로 등록하면 IMAGE_NOT_FOUND이고, 먼저 저장한 상품도 DB에 남지 않는다")
    void productIsRolledBackWhenImageLinkFails() {
        Admin admin = Admin.create(ADMIN_LOGIN_ID, "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "롤백관리자", LocalDateTime.of(2026, 12, 8, 10, 0));
        adminMapper.insert(admin);
        long sellerId = approvedSeller(admin.getAdminId(), MEMBER_LOGIN_ID, "7777777771");
        long otherSellerId = approvedSeller(admin.getAdminId(), OTHER_LOGIN_ID, "7777777772");

        jdbcTemplate.update("""
                INSERT INTO product_image (seller_id, storage_key, content_type, size_bytes, created_at)
                VALUES (?, ?, 'image/png', 1024, '2026-12-08 10:00:00')
                """, otherSellerId, "products/2026/12/" + UUID.randomUUID() + ".png");
        long othersImageId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        assertThatThrownBy(() -> productService.create(sellerId,
                new ProductCreateRequest("롤백 상품", 1L, 30_000L, 3_000L, othersImageId)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.IMAGE_NOT_FOUND);

        // 서비스 안에서 INSERT는 실행됐지만, 예외로 트랜잭션이 롤백되어 남지 않는다
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product WHERE seller_id = ?", Integer.class, sellerId)).isZero();
        // 남의 이미지는 건드리지 않았다
        assertThat(jdbcTemplate.queryForObject(
                "SELECT product_id FROM product_image WHERE product_image_id = ?", Long.class, othersImageId)).isNull();
    }

    private long approvedSeller(long adminId, String loginId, String businessNumber) {
        long memberId = signupService.signup(new SignupRequest(loginId, "Test1234!", "롤백판매자")).memberId();
        long id = sellerApplicationService.apply(memberId, new SellerApplicationRequest(businessNumber, "롤백공방",
                new SellerApplicationRequest.AccountRequest("004", "0000000000123", "홍길동"))).sellerId();
        sellerReviewService.approve(adminId, id);
        return id;
    }
}