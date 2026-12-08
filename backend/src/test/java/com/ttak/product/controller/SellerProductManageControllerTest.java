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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 내 상품 관리(목록·수정·판매 중지·삭제)를 Security, 판매자 확인, DB까지 확인한다.
 * 핵심: 남의 상품과 삭제된 상품은 모두 404 (api.md 1.4).
 */
@IntegrationTest
@Transactional
class SellerProductManageControllerTest {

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
    private String token;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        Admin admin = Admin.create("manageadmin01", "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "관리관리자", LocalDateTime.of(2026, 12, 8, 10, 0));
        adminMapper.insert(admin);
        adminId = admin.getAdminId();

        long memberId = signupService.signup(new SignupRequest("manageseller01", "Test1234!", "관리판매자")).memberId();
        token = jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
        sellerId = approvedSeller(memberId, "8888888881");
    }

    // =================================================================
    // 목록
    // =================================================================

    @Test
    @DisplayName("[FR-PRD-02] 내 상품만, 삭제한 상품은 빼고, 최신순으로 나온다. 대표 이미지 주소가 붙는다")
    void listMyProducts() throws Exception {
        long first = insertProductWithImage(sellerId, "ON_SALE");
        long second = insertProductWithImage(sellerId, "STOPPED");
        insertProductWithImage(sellerId, "DELETED");
        insertProductWithImage(otherSeller(), "ON_SALE");   // 남의 상품

        String body = mockMvc.perform(get("/api/seller/products").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].productId").value(second))   // 최신순
                .andExpect(jsonPath("$.data.content[1].productId").value(first))
                .andReturn().getResponse().getContentAsString();

        assertThat((String) JsonPath.read(body, "$.data.content[0].mainImageUrl")).startsWith("/images/products/");
        assertThat((String) JsonPath.read(body, "$.data.content[0].categoryName")).isEqualTo("의류");
    }

    @Test
    @DisplayName("[FR-PRD-02] status=STOPPED면 판매 중지만, status=DELETED는 400")
    void listByStatus() throws Exception {
        insertProductWithImage(sellerId, "ON_SALE");
        long stopped = insertProductWithImage(sellerId, "STOPPED");

        mockMvc.perform(get("/api/seller/products").param("status", "STOPPED").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].productId").value(stopped));
        mockMvc.perform(get("/api/seller/products").param("status", "DELETED").header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isBadRequest());
    }

    // =================================================================
    // 수정
    // =================================================================

    @Test
    @DisplayName("[FR-PRD-02] 수정하면 값이 바뀌고, 상태는 그대로다")
    void update() throws Exception {
        long productId = insertProductWithImage(sellerId, "STOPPED");

        update(productId, 2, 45_000, 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("STOPPED"));

        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT category_id, name, price, shipping_fee, status FROM product WHERE product_id = ?", productId);
        assertThat(((Number) row.get("category_id")).longValue()).isEqualTo(2L);
        assertThat(((Number) row.get("price")).longValue()).isEqualTo(45_000L);
        assertThat(((Number) row.get("shipping_fee")).longValue()).isZero();
        assertThat(row.get("name")).isEqualTo("새 이름");
    }

    @Test
    @DisplayName("[API 1.4] 남의 상품, 삭제한 상품, 없는 상품을 수정하면 모두 404 PRODUCT_NOT_FOUND")
    void cannotUpdateOthersOrDeleted() throws Exception {
        long others = insertProductWithImage(otherSeller(), "ON_SALE");
        long deleted = insertProductWithImage(sellerId, "DELETED");

        for (long id : new long[]{others, deleted, 999_999L}) {
            update(id, 1, 10_000, 0)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("PRODUCT_NOT_FOUND"));
        }
        // 남의 상품은 정말 안 바뀌었다
        assertThat(jdbcTemplate.queryForObject("SELECT name FROM product WHERE product_id = ?", String.class, others))
                .isEqualTo("기존 상품");
    }

    // =================================================================
    // 판매 중지·재개
    // =================================================================

    @Test
    @DisplayName("[FR-PRD-02] 판매 중지 → 재개, 같은 상태로 두 번 보내도 200")
    void stopAndResume() throws Exception {
        long productId = insertProductWithImage(sellerId, "ON_SALE");

        changeStatus(productId, "STOPPED").andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("STOPPED"));
        changeStatus(productId, "STOPPED").andExpect(status().isOk());   // 두 번
        changeStatus(productId, "ON_SALE").andExpect(status().isOk());

        assertThat(statusOf(productId)).isEqualTo("ON_SALE");
    }

    @Test
    @DisplayName("[FR-PRD-02] 상태 변경으로 삭제할 수 없고(400), 삭제된 상품은 되살릴 수 없다(404)")
    void statusCannotDeleteOrRevive() throws Exception {
        long productId = insertProductWithImage(sellerId, "ON_SALE");
        long deleted = insertProductWithImage(sellerId, "DELETED");

        changeStatus(productId, "DELETED").andExpect(status().isBadRequest());
        changeStatus(deleted, "ON_SALE").andExpect(status().isNotFound());
        assertThat(statusOf(deleted)).isEqualTo("DELETED");
    }

    // =================================================================
    // 삭제
    // =================================================================

    @Test
    @DisplayName("[FR-PRD-05] 삭제하면 DELETED와 삭제 시각이 저장되고, 다시 지우면 404")
    void deleteProduct() throws Exception {
        long productId = insertProductWithImage(sellerId, "ON_SALE");

        mockMvc.perform(delete("/api/seller/products/{id}", productId).header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELETED"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT deleted_at FROM product WHERE product_id = ?", Object.class, productId)).isNotNull();

        mockMvc.perform(delete("/api/seller/products/{id}", productId).header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("[8-2 약점 2] 삭제한 상품의 이미지는 더 이상 내려주지 않는다 (404)")
    void deletedProductImageIsHidden() throws Exception {
        long productId = insertProductWithImage(sellerId, "ON_SALE");
        String storageKey = jdbcTemplate.queryForObject(
                "SELECT storage_key FROM product_image WHERE product_id = ?", String.class, productId);
        // 파일은 없어도 된다: DB 조회 단계에서 404가 나는지만 본다 (파일 확인보다 먼저)

        mockMvc.perform(delete("/api/seller/products/{id}", productId).header(HttpHeaders.AUTHORIZATION, bearer()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/images/" + storageKey)).andExpect(status().isNotFound());
    }

    // =================================================================
    // 도우미
    // =================================================================

    private long approvedSeller(long memberId, String businessNumber) {
        long id = sellerApplicationService.apply(memberId, new SellerApplicationRequest(businessNumber, "관리공방",
                new SellerApplicationRequest.AccountRequest("004", "0000000000123", "홍길동"))).sellerId();
        sellerReviewService.approve(adminId, id);
        return id;
    }

    private long otherSeller() {
        long memberId = signupService.signup(new SignupRequest("manageseller02", "Test1234!", "다른판매자")).memberId();
        return approvedSeller(memberId, "8888888882");
    }

    /** 상품 + 대표 이미지를 DB에 바로 넣는다 (등록 API는 8-3 테스트가 확인) */
    private long insertProductWithImage(long ownerSellerId, String status) {
        jdbcTemplate.update("""
                INSERT INTO product (seller_id, category_id, name, price, shipping_fee, status, deleted_at, created_at, updated_at)
                VALUES (?, 1, '기존 상품', 10000, 3000, ?, ?, ?, ?)
                """, ownerSellerId, status, "DELETED".equals(status) ? NOW : null, NOW, NOW);
        long productId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO product_image (seller_id, product_id, storage_key, content_type, size_bytes, sort_order, is_main, created_at)
                VALUES (?, ?, ?, 'image/png', 1024, 0, TRUE, ?)
                """, ownerSellerId, productId, "products/2026/12/" + UUID.randomUUID() + ".png", NOW);
        return productId;
    }

    private String statusOf(long productId) {
        return jdbcTemplate.queryForObject("SELECT status FROM product WHERE product_id = ?", String.class, productId);
    }

    private String bearer() {
        return "Bearer " + token;
    }

    private ResultActions update(long productId, long categoryId, long price, long shippingFee) throws Exception {
        return mockMvc.perform(put("/api/seller/products/{id}", productId)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "  새 이름  ", "categoryId": %d, "price": %d, "shippingFee": %d}
                        """.formatted(categoryId, price, shippingFee)));
    }

    private ResultActions changeStatus(long productId, String status) throws Exception {
        return mockMvc.perform(patch("/api/seller/products/{id}/status", productId)
                .header(HttpHeaders.AUTHORIZATION, bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"status": "%s"}
                        """.formatted(status)));
    }
}