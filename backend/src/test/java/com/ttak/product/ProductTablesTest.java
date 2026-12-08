package com.ttak.product;

import com.ttak.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V5 마이그레이션(category, product, product_image)의 제약이 잘못된 데이터를 막는지 확인한다.
 * 방식은 AuthTablesTest, SellerTablesTest와 같다.
 */
@IntegrationTest
@Transactional
class ProductTablesTest {

    private static final String NOW = "2026-12-08 10:00:00";
    private static final String FAKE_HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long sellerId;
    private long categoryId;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("""
                INSERT INTO member (login_id, password_hash, nickname, status, created_at, updated_at)
                VALUES ('producttable01', ?, '상품테이블', 'ACTIVE', ?, ?)
                """, FAKE_HASH, NOW, NOW);
        long memberId = lastInsertId();
        jdbcTemplate.update("""
                INSERT INTO seller (member_id, business_number, business_name, status, approved_at, created_at, updated_at)
                VALUES (?, '9999999999', '상품공방', 'APPROVED', ?, ?, ?)
                """, memberId, NOW, NOW, NOW);
        sellerId = lastInsertId();
        categoryId = jdbcTemplate.queryForObject("SELECT category_id FROM category WHERE code = 'ETC'", Long.class);
    }

    // category
    @Test
    @DisplayName("[ERD category] 기본 카테고리 3개가 마이그레이션으로 들어가 있다")
    void defaultCategoriesExist() {
        List<String> codes = jdbcTemplate.queryForList("SELECT code FROM category ORDER BY code", String.class);

        assertThat(codes).containsExactly("CLOTHING", "ETC", "FOOD");
    }

    // product
    @Test
    @DisplayName("[ERD product] 정상 상품은 저장된다")
    void validProductIsSaved() {
        assertThatNoException().isThrownBy(() -> insertProduct(30_000, 3_000, "ON_SALE", null));
    }

    @Test
    @DisplayName("[E-01, S-08] 가격은 100원 ~ 1억 원 (ck_product_price)")
    void priceRange() {
        assertThatNoException().isThrownBy(() -> insertProduct(100, 0, "ON_SALE", null));
        assertThatNoException().isThrownBy(() -> insertProduct(100_000_000, 0, "ON_SALE", null));

        assertRejected(() -> insertProduct(99, 0, "ON_SALE", null), "ck_product_price");
        assertRejected(() -> insertProduct(100_000_001, 0, "ON_SALE", null), "ck_product_price");
    }

    @Test
    @DisplayName("[E-01, S-08] 배송비는 0원 ~ 10만 원 (ck_product_shipping_fee)")
    void shippingFeeRange() {
        assertRejected(() -> insertProduct(10_000, -1, "ON_SALE", null), "ck_product_shipping_fee");
        assertRejected(() -> insertProduct(10_000, 100_001, "ON_SALE", null), "ck_product_shipping_fee");
    }

    @Test
    @DisplayName("[ERD product] 정해진 상태가 아니면 거부한다 (ck_product_status)")
    void unknownStatusIsRejected() {
        assertRejected(() -> insertProduct(10_000, 0, "SELLING", null), "ck_product_status");
    }

    @Test
    @DisplayName("[ERD product] 삭제 상태인데 삭제 시각이 없으면 거부한다 (ck_product_deleted_at)")
    void deletedRequiresDeletedAt() {
        assertRejected(() -> insertProduct(10_000, 0, "DELETED", null), "ck_product_deleted_at");
        assertThatNoException().isThrownBy(() -> insertProduct(10_000, 0, "DELETED", NOW));
    }

    @Test
    @DisplayName("[ERD product] 공백만 있는 상품명은 거부한다 (ck_product_name)")
    void blankNameIsRejected() {
        assertRejected(() -> jdbcTemplate.update("""
                INSERT INTO product (seller_id, category_id, name, price, shipping_fee, status, created_at, updated_at)
                VALUES (?, ?, '   ', 10000, 0, 'ON_SALE', ?, ?)
                """, sellerId, categoryId, NOW, NOW), "ck_product_name");
    }

    @Test
    @DisplayName("[ERD product] 없는 카테고리의 상품은 거부한다 (fk_product_category)")
    void unknownCategoryIsRejected() {
        categoryId = 999_999L;

        assertThatThrownBy(() -> insertProduct(10_000, 0, "ON_SALE", null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_product_category");
    }

    // product_image
    @Test
    @DisplayName("[E-04] 업로드 직후 이미지(상품 없음)는 여러 개여도 된다")
    void manyUnlinkedImagesAreAllowed() {
        insertImage(null, "products/a.jpg", "image/jpeg", null, false);
        insertImage(null, "products/b.jpg", "image/jpeg", null, false);

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_image WHERE seller_id = ?", Integer.class, sellerId)).isEqualTo(2);
    }

    @Test
    @DisplayName("[S-03] JPEG·PNG·WebP 말고는 DB도 거부한다. SVG는 스크립트를 넣을 수 있다 (ck_product_image_content_type)")
    void onlyAllowedContentTypes() {
        assertRejected(() -> insertImage(null, "products/x.svg", "image/svg+xml", null, false),
                "ck_product_image_content_type");
        assertRejected(() -> insertImage(null, "products/x.gif", "image/gif", null, false),
                "ck_product_image_content_type");
    }

    @Test
    @DisplayName("[S-03] 같은 저장 경로는 두 번 쓸 수 없다 (uk_product_image_storage_key)")
    void duplicateStorageKeyIsRejected() {
        insertImage(null, "products/a.jpg", "image/jpeg", null, false);

        assertThatThrownBy(() -> insertImage(null, "products/a.jpg", "image/jpeg", null, false))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_product_image_storage_key");
    }

    @Test
    @DisplayName("[E-04] 상품에 연결되지 않은 이미지는 대표·순서를 가질 수 없다 (ck_product_image_link)")
    void unlinkedImageCannotBeMain() {
        assertRejected(() -> insertImage(null, "products/a.jpg", "image/jpeg", 0, true), "ck_product_image_link");
    }

    @Test
    @DisplayName("[ERD product_image] 한 상품의 대표 이미지는 하나뿐이다 (uk_product_image_main)")
    void onlyOneMainImagePerProduct() {
        long productId = insertProduct(10_000, 0, "ON_SALE", null);
        insertImage(productId, "products/a.jpg", "image/jpeg", 0, true);

        assertThatThrownBy(() -> insertImage(productId, "products/b.jpg", "image/jpeg", 1, true))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_product_image_main");
    }

    @Test
    @DisplayName("[ERD product_image] 한 상품 안에서 순서가 겹칠 수 없다 (uk_product_image_sort)")
    void sortOrderIsUniquePerProduct() {
        long productId = insertProduct(10_000, 0, "ON_SALE", null);
        insertImage(productId, "products/a.jpg", "image/jpeg", 0, true);

        assertThatThrownBy(() -> insertImage(productId, "products/b.jpg", "image/png", 0, false))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_product_image_sort");
    }

    @Test
    @DisplayName("[ERD product_image] 0바이트 파일은 거부한다 (ck_product_image_size)")
    void emptyFileIsRejected() {
        assertRejected(() -> jdbcTemplate.update("""
                INSERT INTO product_image (seller_id, storage_key, content_type, size_bytes, created_at)
                VALUES (?, 'products/empty.jpg', 'image/jpeg', 0, ?)
                """, sellerId, NOW), "ck_product_image_size");
    }

    // =================================================================
    // 도우미
    // =================================================================

    private long insertProduct(long price, long shippingFee, String status, String deletedAt) {
        jdbcTemplate.update("""
                INSERT INTO product (seller_id, category_id, name, price, shipping_fee, status, deleted_at,
                                     created_at, updated_at)
                VALUES (?, ?, '테스트 상품', ?, ?, ?, ?, ?, ?)
                """, sellerId, categoryId, price, shippingFee, status, deletedAt, NOW, NOW);
        return lastInsertId();
    }

    /** productId, sortOrder는 Long/Integer: 연결 전 이미지는 null */
    private void insertImage(Long productId, String storageKey, String contentType, Integer sortOrder, boolean main) {
        jdbcTemplate.update("""
                INSERT INTO product_image (seller_id, product_id, storage_key, content_type, size_bytes,
                                           sort_order, is_main, created_at)
                VALUES (?, ?, ?, ?, 1024, ?, ?, ?)
                """, sellerId, productId, storageKey, contentType, sortOrder, main, NOW);
    }

    private void assertRejected(Runnable insert, String constraint) {
        assertThatThrownBy(insert::run)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining(constraint);
    }

    private long lastInsertId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}