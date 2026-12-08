package com.ttak.product.controller;

import com.ttak.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 공개 상품 API를 로그인 없이 부른다 (FR-PRD-03, A-03).
 *
 * [검색어에 무작위 표시를 넣는 이유]
 * 공개 목록은 DB 전체를 본다. 다른 테스트가 커밋한 상품이 남아 있어도 결과가 흔들리지 않게,
 * 이 테스트의 상품 이름에는 무작위 표시(tag)를 넣고, 그 표시로 검색해서 확인한다.
 */
@IntegrationTest
@Transactional
class PublicProductControllerTest {

    private static final String NOW = "2026-12-08 10:00:00";
    private static final String FAKE_HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private String tag;
    private long approvedSeller;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        tag = "t" + UUID.randomUUID().toString().substring(0, 8);   // 이 테스트에서만 쓰는 이름 표시
        approvedSeller = insertSeller("pubseller01", "9999999991", "APPROVED");
    }

    // =================================================================
    // 목록
    // =================================================================

    @Test
    @DisplayName("[FR-PRD-03] 로그인 없이, 판매 중인 상품만 최신순으로. 상호와 이미지 주소가 붙는다")
    void listOnSaleOnly() throws Exception {
        long older = insertProduct(approvedSeller, 1, tag + " 지갑 A", "ON_SALE");
        long newer = insertProduct(approvedSeller, 1, tag + " 지갑 B", "ON_SALE");
        long stopped = insertProduct(approvedSeller, 1, tag + " 지갑 C", "STOPPED");
        long deleted = insertProduct(approvedSeller, 1, tag + " 지갑 D", "DELETED");

        search("keyword", tag)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2))
                .andExpect(jsonPath("$.data.content[0].productId").value(newer))
                .andExpect(jsonPath("$.data.content[1].productId").value(older))
                .andExpect(jsonPath("$.data.content[*].productId", not(hasItem((int) stopped))))
                .andExpect(jsonPath("$.data.content[*].productId", not(hasItem((int) deleted))))
                .andExpect(jsonPath("$.data.content[0].sellerName").value("공개공방"))
                .andExpect(jsonPath("$.data.content[0].mainImageUrl").value(
                        org.hamcrest.Matchers.startsWith("/images/products/")));
    }

    @Test
    @DisplayName("[8-5] 판매자가 승인 상태가 아니면(판매 중지 등) 상품이 ON_SALE이어도 목록·상세에 안 나온다")
    void hiddenWhenSellerNotApproved() throws Exception {
        long stoppedSeller = insertSeller("pubseller02", "9999999992", "STOPPED");
        long productId = insertProduct(stoppedSeller, 1, tag + " 중지판매자 상품", "ON_SALE");

        search("keyword", tag).andExpect(jsonPath("$.data.totalElements").value(0));
        mockMvc.perform(get("/api/products/{id}", productId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    @DisplayName("[FR-PRD-03] 카테고리로 거른다. 없는 카테고리는 빈 목록")
    void filterByCategory() throws Exception {
        insertProduct(approvedSeller, 1, tag + " 옷", "ON_SALE");
        long food = insertProduct(approvedSeller, 2, tag + " 빵", "ON_SALE");

        mockMvc.perform(get("/api/products").param("keyword", tag).param("categoryId", "2"))
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].productId").value(food))
                .andExpect(jsonPath("$.data.content[0].categoryName").value("식품"));
        mockMvc.perform(get("/api/products").param("keyword", tag).param("categoryId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    // =================================================================
    // 이름 검색 (A-03)
    // =================================================================

    @Test
    @DisplayName("[A-03] '50%'로 검색하면 '500ml 생수'는 안 나오고 '50% 할인 지갑'만 나온다")
    void percentIsLiteral() throws Exception {
        insertProduct(approvedSeller, 2, tag + " 500ml 생수", "ON_SALE");
        long discount = insertProduct(approvedSeller, 1, tag + " 50% 할인 지갑", "ON_SALE");

        search("keyword", tag + " 50%")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].productId").value(discount));
    }

    @Test
    @DisplayName("[A-03] '_'는 아무 글자 하나가 아니라 밑줄 그대로다")
    void underscoreIsLiteral() throws Exception {
        insertProduct(approvedSeller, 3, tag + "ab", "ON_SALE");
        long underscore = insertProduct(approvedSeller, 3, tag + "a_b", "ON_SALE");

        search("keyword", tag + "a_b")
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].productId").value(underscore));
    }

    @Test
    @DisplayName("[A-03] 검색어는 앞뒤 공백을 지운다. 공백만이거나 51자면 400, fields에 keyword")
    void keywordRules() throws Exception {
        long productId = insertProduct(approvedSeller, 1, tag + " 지갑", "ON_SALE");

        search("keyword", "  " + tag + "  ").andExpect(jsonPath("$.data.content[0].productId").value(productId));
        search("keyword", "   ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("keyword"));
        search("keyword", "가".repeat(51)).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("[API 1.5] size가 100을 넘으면 400")
    void sizeLimit() throws Exception {
        search("size", "101").andExpect(status().isBadRequest());
    }

    // =================================================================
    // 상세, 카테고리
    // =================================================================

    @Test
    @DisplayName("[FR-PRD-03] 판매 중인 상품은 상세가 나오고, 판매 중지·삭제·없는 상품은 404")
    void detail() throws Exception {
        long onSale = insertProduct(approvedSeller, 1, tag + " 상세", "ON_SALE");
        long stopped = insertProduct(approvedSeller, 1, tag + " 중지", "STOPPED");
        long deleted = insertProduct(approvedSeller, 1, tag + " 삭제", "DELETED");

        mockMvc.perform(get("/api/products/{id}", onSale))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value(tag + " 상세"))
                .andExpect(jsonPath("$.data.price").value(10000));
        for (long id : new long[]{stopped, deleted, 999_999L}) {
            mockMvc.perform(get("/api/products/{id}", id)).andExpect(status().isNotFound());
        }
    }

    @Test
    @DisplayName("[FR-PRD-01] 카테고리 3개가 ID 순서로 나온다 (로그인 없이)")
    void categories() throws Exception {
        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].code").value("CLOTHING"))
                .andExpect(jsonPath("$.data[2].name").value("기타"));
    }

    // =================================================================
    // 도우미: API 대신 DB에 바로 넣는다 (등록·승인은 다른 테스트가 확인)
    // =================================================================

    private long insertSeller(String loginId, String businessNumber, String status) {
        jdbcTemplate.update("""
                INSERT INTO member (login_id, password_hash, nickname, status, created_at, updated_at)
                VALUES (?, ?, '공개테스트', 'ACTIVE', ?, ?)
                """, loginId, FAKE_HASH, NOW, NOW);
        long memberId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        // 승인·중지면 승인 시각이 있어야 한다 (ck_seller_approved_at)
        jdbcTemplate.update("""
                INSERT INTO seller (member_id, business_number, business_name, status, approved_at, created_at, updated_at)
                VALUES (?, ?, '공개공방', ?, ?, ?, ?)
                """, memberId, businessNumber, status, NOW, NOW, NOW);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private long insertProduct(long sellerId, long categoryId, String name, String status) {
        jdbcTemplate.update("""
                INSERT INTO product (seller_id, category_id, name, price, shipping_fee, status, deleted_at, created_at, updated_at)
                VALUES (?, ?, ?, 10000, 3000, ?, ?, ?, ?)
                """, sellerId, categoryId, name, status, "DELETED".equals(status) ? NOW : null, NOW, NOW);
        long productId = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        jdbcTemplate.update("""
                INSERT INTO product_image (seller_id, product_id, storage_key, content_type, size_bytes, sort_order, is_main, created_at)
                VALUES (?, ?, ?, 'image/png', 1024, 0, TRUE, ?)
                """, sellerId, productId, "products/2026/12/" + UUID.randomUUID() + ".png", NOW);
        return productId;
    }

    private ResultActions search(String param, String value) throws Exception {
        // 목록 확인은 tag 검색으로 범위를 좁힌다. keyword 이외 파라미터만 볼 때는 tag를 같이 넣지 않는다
        return mockMvc.perform(get("/api/products").param(param, value));
    }
}