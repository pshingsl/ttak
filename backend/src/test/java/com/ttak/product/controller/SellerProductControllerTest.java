package com.ttak.product.controller;

import com.jayway.jsonpath.JsonPath;
import com.ttak.IntegrationTest;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.service.SignupService;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.seller.dto.SellerApplicationRequest;
import com.ttak.seller.service.SellerApplicationService;
import com.ttak.seller.service.SellerReviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 상품 등록 API를 Security, 판매자 확인, DB(복합 외래 키 포함)까지 확인한다.
 *
 * 실패했을 때 "상품이 남지 않는지"는 여기서 확인하지 않는다.
 * @Transactional 테스트에서는 서비스가 실패해도 테스트 트랜잭션이 끝나기 전이라 방금 넣은 상품이 그대로 보인다.
 * 진짜 롤백은 ProductCreateRollbackTest(커밋 방식)가 확인한다.
 */
@IntegrationTest
@Transactional
class SellerProductControllerTest {

    private static final String NOW = "2026-12-08 10:00:00";

    @Autowired private WebApplicationContext context;
    @Autowired private SignupService signupService;
    @Autowired private SellerApplicationService sellerApplicationService;
    @Autowired private SellerReviewService sellerReviewService;
    @Autowired private AdminMapper adminMapper;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private long adminId;
    private long sellerId;
    private String sellerToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        Admin admin = Admin.create("productadmin01", "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "상품관리자", LocalDateTime.of(2026, 12, 8, 10, 0));
        adminMapper.insert(admin);
        adminId = admin.getAdminId();

        long memberId = signupService.signup(new SignupRequest("productseller01", "Test1234!", "상품판매자")).memberId();
        sellerToken = tokenOf(memberId);
        sellerId = approvedSeller(memberId, "4444444444");
    }

    @Test
    @DisplayName("[FR-PRD-01] 상품을 등록하면 201, 판매 중, 이미지가 대표·순서 0으로 붙는다")
    void create() throws Exception {
        long imageId = insertUploadedImage(sellerId);

        String body = create(sellerToken, imageId, 1L)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long productId = ((Number) JsonPath.read(body, "$.data.productId")).longValue();

        Map<String, Object> product = jdbcTemplate.queryForMap(
                "SELECT seller_id, status, price, shipping_fee FROM product WHERE product_id = ?", productId);
        assertThat(((Number) product.get("seller_id")).longValue()).isEqualTo(sellerId);
        assertThat(product.get("status")).isEqualTo("ON_SALE");
        assertThat(((Number) product.get("price")).longValue()).isEqualTo(30_000L);

        Map<String, Object> image = jdbcTemplate.queryForMap(
                "SELECT product_id, sort_order, is_main FROM product_image WHERE product_image_id = ?", imageId);
        assertThat(((Number) image.get("product_id")).longValue()).isEqualTo(productId);
        assertThat(((Number) image.get("sort_order")).intValue()).isZero();
        assertThat(image.get("is_main")).isEqualTo(true);
    }

    @Test
    @DisplayName("[E-04] 남의 이미지로 등록하면 404 IMAGE_NOT_FOUND (남의 이미지가 있다는 것도 알려주지 않음)")
    void othersImageIsNotFound() throws Exception {
        long otherMemberId = signupService.signup(new SignupRequest("productseller02", "Test1234!", "다른판매자")).memberId();
        long othersImageId = insertUploadedImage(approvedSeller(otherMemberId, "5555555555"));

        create(sellerToken, othersImageId, 1L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("IMAGE_NOT_FOUND"));
    }

    @Test
    @DisplayName("[E-04] 이미 다른 상품에 쓴 이미지로 또 등록하면 404 IMAGE_NOT_FOUND")
    void usedImageIsNotFound() throws Exception {
        long imageId = insertUploadedImage(sellerId);
        create(sellerToken, imageId, 1L).andExpect(status().isCreated());

        create(sellerToken, imageId, 1L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("IMAGE_NOT_FOUND"));
    }

    @Test
    @DisplayName("[API 4.5] 없는 카테고리면 404 CATEGORY_NOT_FOUND")
    void unknownCategory() throws Exception {
        create(sellerToken, insertUploadedImage(sellerId), 999L)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("CATEGORY_NOT_FOUND"));
    }

    @Test
    @DisplayName("[S-08] 가격이 범위 밖이면 400, fields에 price")
    void invalidPrice() throws Exception {
        mockMvc.perform(post("/api/seller/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "지갑", "categoryId": 1, "price": 99, "shippingFee": 0, "mainImageId": 1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("price"));
    }

    @Test
    @DisplayName("[S-10] 데모 판매자는 상품 20개에서 막힌다 (삭제한 상품은 세지 않음)")
    void demoSellerLimit() throws Exception {
        long demoMemberId = signupService.signup(new SignupRequest("demoseller", "Demo1234!", "데모판매자")).memberId();
        long demoSellerId = approvedSeller(demoMemberId, "6666666666");
        for (int i = 0; i < 19; i++) {
            insertProduct(demoSellerId, "ON_SALE");
        }
        insertProduct(demoSellerId, "DELETED");   // 삭제한 상품: 세지 않는다
        String demoToken = tokenOf(demoMemberId);

        create(demoToken, insertUploadedImage(demoSellerId), 1L).andExpect(status().isCreated());   // 20번째: 성공

        create(demoToken, insertUploadedImage(demoSellerId), 1L)                                     // 21번째: 막힘
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DEMO_PRODUCT_LIMIT"));
    }

    @Test
    @DisplayName("[A-01] 승인되지 않은 회원은 등록할 수 없다 (403)")
    void notApprovedCannotCreate() throws Exception {
        long memberId = signupService.signup(new SignupRequest("notseller02", "Test1234!", "일반회원")).memberId();

        create(tokenOf(memberId), 1L, 1L).andExpect(status().isForbidden());
    }

    // =================================================================
    // 도우미
    // =================================================================

    private long approvedSeller(long memberId, String businessNumber) {
        long id = sellerApplicationService.apply(memberId, new SellerApplicationRequest(businessNumber, "상품공방",
                new SellerApplicationRequest.AccountRequest("004", "0000000000123", "홍길동"))).sellerId();
        sellerReviewService.approve(adminId, id);
        return id;
    }

    /** 업로드 직후 상태의 이미지 행 (파일 없이 DB만. 등록은 파일을 보지 않는다) */
    private long insertUploadedImage(long ownerSellerId) {
        jdbcTemplate.update("""
                INSERT INTO product_image (seller_id, storage_key, content_type, size_bytes, created_at)
                VALUES (?, ?, 'image/png', 1024, ?)
                """, ownerSellerId, "products/2026/12/" + UUID.randomUUID() + ".png", NOW);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void insertProduct(long ownerSellerId, String status) {
        jdbcTemplate.update("""
                INSERT INTO product (seller_id, category_id, name, price, shipping_fee, status, deleted_at, created_at, updated_at)
                VALUES (?, 1, '기존 상품', 10000, 0, ?, ?, ?, ?)
                """, ownerSellerId, status, "DELETED".equals(status) ? NOW : null, NOW, NOW);
    }

    private String tokenOf(long memberId) {
        return jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
    }

    private ResultActions create(String token, long imageId, long categoryId) throws Exception {
        return mockMvc.perform(post("/api/seller/products")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "수제 가죽 지갑", "categoryId": %d, "price": 30000, "shippingFee": 3000, "mainImageId": %d}
                        """.formatted(categoryId, imageId)));
    }
}