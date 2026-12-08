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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V5 마이그레이션(category, product, product_image)의 DB 제약이 정말 잘못된 데이터를 막는지 확인한다.
 * 방식은 AuthTablesTest, SellerTablesTest와 같다: 진짜 MySQL에 직접 INSERT해 보고, 막혀야 할 것이 막히는지 본다.
 */
@IntegrationTest
@Transactional
class ProductTablesTest {

    private static final String NOW = "2026-12-08 10:00:00";
    private static final String FAKE_HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";
    private static final long CLOTHING = 1L;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** 매 테스트마다 판매자 두 명을 만든다 (내 것 / 남의 것 비교용) */
    private long sellerA;
    private long sellerB;

    @BeforeEach
    void setUp() {
        sellerA = insertSeller("prodseller01", "1111111111");
        sellerB = insertSeller("prodseller02", "2222222222");
    }

    // =================================================================
    // category
    // =================================================================

    @Test
    @DisplayName("[ERD category] 기본 카테고리 3개가 정해진 ID로 들어 있다")
    void defaultCategoriesExist() {
        List<String> codes = jdbcTemplate.queryForList(
                "SELECT code FROM category ORDER BY category_id", String.class);

        assertThat(codes).containsExactly("CLOTHING", "FOOD", "ETC");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT category_id FROM category WHERE code = 'CLOTHING'", Long.class)).isEqualTo(1L);
    }

    @Test
    @DisplayName("[ERD category] 같은 코드는 두 번 들어갈 수 없다 (uk_category_code)")
    void duplicateCategoryCodeIsRejected() {
        assertThatThrownBy(() -> jdbcTemplate.update("INSERT INTO category (code, name) VALUES ('FOOD', '먹을것')"))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_category_code");
    }

    // =================================================================
    // product: 값 범위 (E-01, S-08)
    // =================================================================

    @Test
    @DisplayName("[S-08] 가격은 100원 ~ 1억 원. 경계 안쪽은 저장된다")
    void priceBoundariesAreAccepted() {
        assertThatNoException().isThrownBy(() -> insertProduct(sellerA, 100L, 0L));
        assertThatNoException().isThrownBy(() -> insertProduct(sellerA, 100_000_000L, 100_000L));
    }

    @Test
    @DisplayName("[S-08] 가격 99원, 1억 1원은 DB가 거부한다 (ck_product_price)")
    void priceOutOfRangeIsRejected() {
        assertCheckFails(() -> insertProduct(sellerA, 99L, 0L), "ck_product_price");
        assertCheckFails(() -> insertProduct(sellerA, 100_000_001L, 0L), "ck_product_price");
    }

    @Test
    @DisplayName("[S-08] 배송비 -1원, 10만 1원은 DB가 거부한다 (ck_product_shipping_fee)")
    void shippingFeeOutOfRangeIsRejected() {
        assertCheckFails(() -> insertProduct(sellerA, 10_000L, -1L), "ck_product_shipping_fee");
        assertCheckFails(() -> insertProduct(sellerA, 10_000L, 100_001L), "ck_product_shipping_fee");
    }

    @Test
    @DisplayName("[ERD product] 공백만 있는 상품명은 DB가 거부한다 (ck_product_name)")
    void blankNameIsRejected() {
        assertCheckFails(() -> jdbcTemplate.update("""
                INSERT INTO product (seller_id, category_id, name, price, shipping_fee, status, created_at, updated_at)
                VALUES (?, 1, '   ', 10000, 3000, 'ON_SALE', ?, ?)
                """, sellerA, NOW, NOW), "ck_product_name");
    }

    // =================================================================
    // product: 상태와 삭제
    // =================================================================

    @Test
    @DisplayName("[ERD product] 정해진 상태가 아니면 DB가 거부한다 (ck_product_status)")
    void unknownStatusIsRejected() {
        long productId = insertProduct(sellerA, 10_000L, 3_000L);

        assertCheckFails(() -> jdbcTemplate.update(
                "UPDATE product SET status = 'SOLD_OUT' WHERE product_id = ?", productId), "ck_product_status");
    }

    @Test
    @DisplayName("[ERD 0장] 삭제 상태와 삭제 시각은 같이 움직인다 (ck_product_deleted_at)")
    void deletedStatusRequiresDeletedAt() {
        long productId = insertProduct(sellerA, 10_000L, 3_000L);

        // 삭제인데 시각이 없음
        assertCheckFails(() -> jdbcTemplate.update(
                "UPDATE product SET status = 'DELETED' WHERE product_id = ?", productId), "ck_product_deleted_at");
        // 판매 중인데 삭제 시각이 있음
        assertCheckFails(() -> jdbcTemplate.update(
                "UPDATE product SET deleted_at = ? WHERE product_id = ?", NOW, productId), "ck_product_deleted_at");
        // 둘 다 바꾸면 된다
        assertThatNoException().isThrownBy(() -> jdbcTemplate.update(
                "UPDATE product SET status = 'DELETED', deleted_at = ? WHERE product_id = ?", NOW, productId));
    }

    @Test
    @DisplayName("[ERD product] 없는 카테고리의 상품은 DB가 거부한다 (fk_product_category)")
    void unknownCategoryIsRejected() {
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO product (seller_id, category_id, name, price, shipping_fee, status, created_at, updated_at)
                VALUES (?, 999, '상품', 10000, 3000, 'ON_SALE', ?, ?)
                """, sellerA, NOW, NOW))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_product_category");
    }

    // =================================================================
    // product_image: 형식과 연결 상태
    // =================================================================

    @Test
    @DisplayName("[E-04] 업로드 직후 이미지(상품 없음, 순서 없음, 대표 아님)는 저장된다")
    void uploadedImageIsSaved() {
        assertThatNoException().isThrownBy(() -> insertImage(sellerA, "image/jpeg"));
    }

    @Test
    @DisplayName("[S-03] JPEG·PNG·WebP가 아니면 DB가 거부한다 (ck_product_image_content_type)")
    void svgIsRejected() {
        assertCheckFails(() -> insertImage(sellerA, "image/svg+xml"), "ck_product_image_content_type");
        assertCheckFails(() -> insertImage(sellerA, "image/gif"), "ck_product_image_content_type");
    }

    @Test
    @DisplayName("[E-04] 상품에 연결되지 않았는데 대표 이미지일 수 없다 (ck_product_image_link)")
    void unlinkedImageCannotBeMain() {
        long imageId = insertImage(sellerA, "image/png");

        assertCheckFails(() -> jdbcTemplate.update(
                "UPDATE product_image SET is_main = TRUE WHERE product_image_id = ?", imageId), "ck_product_image_link");
    }

    @Test
    @DisplayName("[E-04] 내 이미지를 내 상품에 연결할 수 있다 (ERD의 연결 UPDATE 그대로)")
    void linkOwnImageToOwnProduct() {
        long productId = insertProduct(sellerA, 10_000L, 3_000L);
        long imageId = insertImage(sellerA, "image/jpeg");

        int updated = link(imageId, productId, sellerA, 0, true);

        assertThat(updated).isEqualTo(1);
    }

    @Test
    @DisplayName("[E-04] 내 이미지를 남의 상품에 붙이면 DB가 거부한다 (복합 외래 키 fk_product_image_product)")
    void cannotLinkOwnImageToOthersProduct() {
        long othersProductId = insertProduct(sellerB, 10_000L, 3_000L);
        long myImageId = insertImage(sellerA, "image/jpeg");

        // 서비스가 실수로 남의 productId를 넘긴 경우. "내가 올렸고 안 쓴 이미지" 조건은 통과하지만,
        // 이미지의 (상품, 판매자) = (B의 상품, A)라 상품 테이블에 그런 조합이 없어서 막힌다
        assertThatThrownBy(() -> link(myImageId, othersProductId, sellerA, 0, true))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_product_image_product");
    }

    @Test
    @DisplayName("[ERD product_image] 한 상품에 대표 이미지는 한 장뿐이다 (uk_product_image_main)")
    void onlyOneMainImagePerProduct() {
        long productId = insertProduct(sellerA, 10_000L, 3_000L);
        link(insertImage(sellerA, "image/jpeg"), productId, sellerA, 0, true);
        long second = insertImage(sellerA, "image/png");

        assertThatThrownBy(() -> link(second, productId, sellerA, 1, true))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_product_image_main");
        // 대표가 아니면 같은 상품에 여러 장 붙일 수 있다 (P2 여러 장 업로드)
        assertThatNoException().isThrownBy(() -> link(second, productId, sellerA, 1, false));
    }

    @Test
    @DisplayName("[ERD product_image] 한 상품 안에서 순서가 겹치면 DB가 거부한다 (uk_product_image_sort)")
    void sortOrderIsUniquePerProduct() {
        long productId = insertProduct(sellerA, 10_000L, 3_000L);
        link(insertImage(sellerA, "image/jpeg"), productId, sellerA, 0, true);

        assertThatThrownBy(() -> link(insertImage(sellerA, "image/png"), productId, sellerA, 0, false))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_product_image_sort");
    }

    @Test
    @DisplayName("[ERD product_image] 0바이트 파일은 DB가 거부한다 (ck_product_image_size)")
    void emptyFileIsRejected() {
        assertCheckFails(() -> jdbcTemplate.update("""
                INSERT INTO product_image (seller_id, storage_key, content_type, size_bytes, created_at)
                VALUES (?, ?, 'image/jpeg', 0, ?)
                """, sellerA, "products/test/" + UUID.randomUUID() + ".jpg", NOW), "ck_product_image_size");
    }

    // =================================================================
    // 도우미
    // =================================================================

    /** 회원 + 승인된 판매자를 만들고 seller_id를 돌려준다 */
    private long insertSeller(String loginId, String businessNumber) {
        jdbcTemplate.update("""
                INSERT INTO member (login_id, password_hash, nickname, status, created_at, updated_at)
                VALUES (?, ?, '상품테스트', 'ACTIVE', ?, ?)
                """, loginId, FAKE_HASH, NOW, NOW);
        long memberId = lastInsertId();
        jdbcTemplate.update("""
                INSERT INTO seller (member_id, business_number, business_name, status, approved_at, created_at, updated_at)
                VALUES (?, ?, '상품공방', 'APPROVED', ?, ?, ?)
                """, memberId, businessNumber, NOW, NOW, NOW);
        return lastInsertId();
    }

    private long insertProduct(long sellerId, long price, long shippingFee) {
        jdbcTemplate.update("""
                INSERT INTO product (seller_id, category_id, name, price, shipping_fee, status, created_at, updated_at)
                VALUES (?, ?, '수제 가죽 지갑', ?, ?, 'ON_SALE', ?, ?)
                """, sellerId, CLOTHING, price, shippingFee, NOW, NOW);
        return lastInsertId();
    }

    /** 업로드 직후 상태의 이미지 (상품 없음). storage_key는 유니크라 매번 새로 만든다 */
    private long insertImage(long sellerId, String contentType) {
        jdbcTemplate.update("""
                INSERT INTO product_image (seller_id, storage_key, content_type, size_bytes, created_at)
                VALUES (?, ?, ?, 1024, ?)
                """, sellerId, "products/test/" + UUID.randomUUID() + ".jpg", contentType, NOW);
        return lastInsertId();
    }

    /** ERD의 연결 UPDATE와 같은 모양. 바뀐 행 수를 돌려준다 */
    private int link(long imageId, long productId, long sellerId, int sortOrder, boolean isMain) {
        return jdbcTemplate.update("""
                UPDATE product_image
                   SET product_id = ?, sort_order = ?, is_main = ?
                 WHERE product_image_id = ? AND seller_id = ? AND (product_id IS NULL OR product_id = ?)
                """, productId, sortOrder, isMain, imageId, sellerId, productId);
    }

    private void assertCheckFails(Runnable action, String constraintName) {
        assertThatThrownBy(action::run)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining(constraintName);
    }

    private long lastInsertId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}