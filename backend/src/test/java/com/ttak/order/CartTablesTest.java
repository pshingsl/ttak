package com.ttak.order;

import com.ttak.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V7 마이그레이션(cart_item)의 DB 제약 */
@IntegrationTest
@Transactional
class CartTablesTest {

    @Autowired private JdbcTemplate jdbcTemplate;

    private OrderTestData data;
    private long buyerId;
    private long productId;

    @BeforeEach
    void setUp() {
        data = new OrderTestData(jdbcTemplate);
        buyerId = data.member("cartbuyer01");
        productId = data.product(data.seller("cartseller01", "1212121201"));
    }

    @Test
    @DisplayName("[FR-ORD-01] 수량 1과 99는 담을 수 있다")
    void quantityBoundaries() {
        assertThatNoException().isThrownBy(() -> insert(buyerId, productId, 1));
        long otherProduct = data.product(data.seller("cartseller02", "1212121202"));
        assertThatNoException().isThrownBy(() -> insert(buyerId, otherProduct, 99));
    }

    @Test
    @DisplayName("[E-01] 수량 0, 100은 DB가 거부한다 (ck_cart_item_quantity)")
    void quantityOutOfRange() {
        assertCheckFails(() -> insert(buyerId, productId, 0), "ck_cart_item_quantity");
        assertCheckFails(() -> insert(buyerId, productId, 100), "ck_cart_item_quantity");
    }

    @Test
    @DisplayName("[ERD cart_item] 같은 회원이 같은 상품을 두 줄로 담을 수 없다 (uk_cart_item_member_product)")
    void sameProductTwiceIsRejected() {
        insert(buyerId, productId, 1);

        assertThatThrownBy(() -> insert(buyerId, productId, 2))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_cart_item_member_product");
    }

    @Test
    @DisplayName("[ERD cart_item] 다른 회원은 같은 상품을 담을 수 있다")
    void otherMemberCanAddSameProduct() {
        insert(buyerId, productId, 1);

        assertThatNoException().isThrownBy(() -> insert(data.member("cartbuyer02"), productId, 1));
    }

    private void insert(long memberId, long product, int quantity) {
        jdbcTemplate.update("""
                INSERT INTO cart_item (member_id, product_id, quantity, created_at) VALUES (?, ?, ?, ?)
                """, memberId, product, quantity, OrderTestData.NOW);
    }

    private static void assertCheckFails(Runnable action, String constraintName) {
        assertThatThrownBy(action::run).isInstanceOf(DataAccessException.class).hasMessageContaining(constraintName);
    }
}