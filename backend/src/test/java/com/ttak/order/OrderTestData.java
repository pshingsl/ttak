package com.ttak.order;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 주문 관련 테스트가 쓰는 데이터 도우미. API를 거치지 않고 DB에 바로 넣는다.
 * (회원가입·판매자 승인·상품 등록은 각자의 테스트가 이미 확인했다. 여기서는 주문 확인에 필요한 최소한만)
 *
 * 각 메서드는 만든 행의 ID를 돌려준다. @Transactional 테스트 안에서 쓰면 테스트가 끝날 때 함께 되돌려진다.
 */
public class OrderTestData {

    public static final String NOW = "2026-12-09 10:00:00";
    private static final String FAKE_HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";

    private final JdbcTemplate jdbcTemplate;

    public OrderTestData(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long member(String loginId) {
        jdbcTemplate.update("""
                INSERT INTO member (login_id, password_hash, nickname, status, created_at, updated_at)
                VALUES (?, ?, '주문테스트', 'ACTIVE', ?, ?)
                """, loginId, FAKE_HASH, NOW, NOW);
        return lastId();
    }

    /** 승인된 판매자 (회원도 같이 만든다) */
    public long seller(String loginId, String businessNumber) {
        long memberId = member(loginId);
        jdbcTemplate.update("""
                INSERT INTO seller (member_id, business_number, business_name, status, approved_at, created_at, updated_at)
                VALUES (?, ?, '주문공방', 'APPROVED', ?, ?, ?)
                """, memberId, businessNumber, NOW, NOW, NOW);
        return lastId();
    }

    /** 판매자의 회원 ID. 판매자 본인 토큰을 만들 때 (POL-38 자기 상품 구매 확인) */
    public long memberIdOfSeller(long sellerId) {
        return jdbcTemplate.queryForObject("SELECT member_id FROM seller WHERE seller_id = ?", Long.class, sellerId);
    }

    /** 판매 중인 의류 상품 (10,000원, 배송비 3,000원) */
    public long product(long sellerId) {
        return product(sellerId, 10_000, 3_000, "ON_SALE");
    }

    /** 가격·배송비·상태를 정한 상품. DELETED면 삭제 시각도 넣는다 (ck_product_deleted_at) */
    public long product(long sellerId, long price, long shippingFee, String status) {
        jdbcTemplate.update("""
                INSERT INTO product (seller_id, category_id, name, price, shipping_fee, status, deleted_at, created_at, updated_at)
                VALUES (?, 1, '주문 테스트 상품', ?, ?, ?, ?, ?, ?)
                """, sellerId, price, shippingFee, status, "DELETED".equals(status) ? NOW : null, NOW, NOW);
        return lastId();
    }

    /** 장바구니 줄. API의 검사(판매 중, 자기 상품)를 거치지 않으니, 상태를 바꾼 뒤의 화면을 만들 때 쓴다 */
    public long cartItem(long memberId, long productId, int quantity) {
        jdbcTemplate.update("""
                INSERT INTO cart_item (member_id, product_id, quantity, created_at) VALUES (?, ?, ?, ?)
                """, memberId, productId, quantity, NOW);
        return lastId();
    }

    /** 결제 대기(READY) 결제. orderNo는 Toss 규칙(영문·숫자·-·_ 6~64자)을 지킨다 */
    public long readyPayment(long buyerMemberId, String orderNo, long totalAmount) {
        jdbcTemplate.update("""
                INSERT INTO payment (order_no, member_id, total_amount, receiver_name, receiver_phone, zip_code, address,
                                     status, created_at, updated_at)
                VALUES (?, ?, ?, '홍길동', '01000000000', '01234', '서울시 테스트구', 'READY', ?, ?)
                """, orderNo, buyerMemberId, totalAmount, NOW, NOW);
        return lastId();
    }

    /** 결제 전(PAYMENT_PENDING) 판매자별 주문 */
    public long sellerOrder(long paymentId, long sellerId, long itemAmount, long shippingFee) {
        jdbcTemplate.update("""
                INSERT INTO seller_order (payment_id, seller_id, item_amount, shipping_fee, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'PAYMENT_PENDING', ?, ?)
                """, paymentId, sellerId, itemAmount, shippingFee, NOW, NOW);
        return lastId();
    }

    /**
     * 주문됨(ORDERED) 주문 상품. amount = unitPrice × quantity로 넣는다.
     * sellerId: 판매자별 주문의 판매자이자 상품의 판매자여야 한다 (복합 외래 키, 9-1 약점 2)
     */
    public long orderItem(long sellerOrderId, long sellerId, long productId, long unitPrice, int quantity) {
        jdbcTemplate.update("""
                INSERT INTO order_item (seller_order_id, seller_id, product_id, product_name, unit_price, quantity, amount,
                                        category_id, fee_rate_bps, status, created_at, updated_at)
                VALUES (?, ?, ?, '주문 테스트 상품', ?, ?, ?, 1, 1200, 'ORDERED', ?, ?)
                """, sellerOrderId, sellerId, productId, unitPrice, quantity, unitPrice * quantity, NOW, NOW);
        return lastId();
    }

    /**
     * 결제 승인됨으로 바꾼다: 결제 APPROVED, 이 결제의 판매자별 주문 PAID (T-02, T-11).
     * 승인 흐름 자체는 9-5 테스트가 확인했다. 여기서는 "결제된 주문" 데이터를 빨리 만드는 용도
     */
    public void approvePayment(long paymentId) {
        jdbcTemplate.update("""
                UPDATE payment SET status = 'APPROVED', pg_payment_key = ?, approved_at = ? WHERE payment_id = ?
                """, "tgen_testdata_" + paymentId, NOW, paymentId);
        jdbcTemplate.update("UPDATE seller_order SET status = 'PAID' WHERE payment_id = ?", paymentId);
    }

    /** 결제 거절됨으로 바꾼다: 결제 FAILED, 이 결제의 판매자별 주문 CANCELED (T-03, T-12) */
    public void failPayment(long paymentId) {
        jdbcTemplate.update("""
                UPDATE payment SET status = 'FAILED', failure_code = 'REJECT_CARD_COMPANY' WHERE payment_id = ?
                """, paymentId);
        jdbcTemplate.update("UPDATE seller_order SET status = 'CANCELED' WHERE payment_id = ?", paymentId);
    }

    /** 발송 상태로 (ck_seller_order_shipped: 택배사·송장번호·발송 시각) */
    public void markShipped(long sellerOrderId, String shippedAt) {
        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'SHIPPED', courier = 'CJ', tracking_no = '123456789012', shipped_at = ?
                WHERE seller_order_id = ?""", shippedAt, sellerOrderId);
    }

    /**
     * 배송 완료 상태로 (ck_seller_order_delivered) + 주문 상품마다 자동 확정 예정 시각.
     * 발송 칸이 없으면 CHECK에 걸리므로 발송 칸도 함께 채운다
     */
    public void markDelivered(long sellerOrderId, String deliveredAt, String autoConfirmAt) {
        jdbcTemplate.update("""
                UPDATE seller_order SET status = 'DELIVERED', courier = 'CJ', tracking_no = '123456789012',
                       shipped_at = '2026-12-01 09:00:00', delivered_at = ?, delivered_by_type = 'SELLER'
                WHERE seller_order_id = ?""", deliveredAt, sellerOrderId);
        jdbcTemplate.update("UPDATE order_item SET auto_confirm_at = ? WHERE seller_order_id = ?", autoConfirmAt,
                sellerOrderId);
    }

    public long lastId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}