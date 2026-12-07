package com.ttak.seller;

import com.ttak.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * V3 마이그레이션(seller, seller_account)의 DB 제약이 정말 잘못된 데이터를 막는지 확인한다.
 * 방식은 AuthTablesTest와 같다: 진짜 MySQL에 직접 INSERT해 보고, 막혀야 할 것이 막히는지 본다.
 *
 * 제약 이름까지 확인하는 이유: 7-3에서 GlobalExceptionHandler가 제약 이름을 보고 에러 코드를 고른다.
 * 이름이 바뀌면 409 대신 500이 나가므로, 여기서 이름을 고정해 둔다.
 */
@IntegrationTest
@Transactional
class SellerTablesTest {

    private static final String NOW = "2026-12-08 10:00:00";
    private static final String FAKE_HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";
    private static final String BUSINESS_NUMBER = "1234567890";

    /** 암호문처럼 생긴 30바이트 (최소 길이). 내용은 DB가 검사하지 않는다. */
    private static final byte[] FAKE_ENC = new byte[30];

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // seller: 회원 한 명은 판매자 하나
    @Test
    @DisplayName("[ERD seller] 승인 대기 판매자는 저장된다")
    void pendingSellerIsSaved() {
        long memberId = insertMember("seller01");

        assertThatNoException().isThrownBy(() -> insertSeller(memberId, BUSINESS_NUMBER, "PENDING"));
    }

    @Test
    @DisplayName("[ERD seller] 같은 회원이 판매자를 두 번 만들 수 없다 (uk_seller_member)")
    void oneSellerPerMember() {
        long memberId = insertMember("seller01");
        insertSeller(memberId, BUSINESS_NUMBER, "PENDING");

        assertThatThrownBy(() -> insertSeller(memberId, "1111111111", "PENDING"))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_seller_member");
    }

    @Test
    @DisplayName("[ERD seller] 없는 회원의 판매자는 DB가 거부한다 (fk_seller_member)")
    void unknownMemberIsRejected() {
        assertThatThrownBy(() -> insertSeller(999_999L, BUSINESS_NUMBER, "PENDING"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_seller_member");
    }

    // seller: 사업자번호는 살아 있는 판매자끼리만 겹치지 않는다 (E-02)
    @Test
    @DisplayName("[E-02] 승인 대기 중인 사업자번호로 다른 회원이 신청하면 막힌다 (uk_seller_active_business_number)")
    void activeBusinessNumberCannotBeShared() {
        insertSeller(insertMember("seller01"), BUSINESS_NUMBER, "PENDING");

        assertThatThrownBy(() -> insertSeller(insertMember("seller02"), BUSINESS_NUMBER, "PENDING"))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_seller_active_business_number");
    }

    @Test
    @DisplayName("[E-02] 반려된 신청의 사업자번호는 풀려서, 진짜 주인이 신청할 수 있다")
    void rejectedBusinessNumberIsReleased() {
        // 남의 사업자번호로 먼저 신청했다가 반려된 경우
        insertSeller(insertMember("faker01"), BUSINESS_NUMBER, "REJECTED");

        // 진짜 주인은 같은 번호로 신청할 수 있어야 한다
        assertThatNoException().isThrownBy(() -> insertSeller(insertMember("owner01"), BUSINESS_NUMBER, "PENDING"));
    }

    @Test
    @DisplayName("[E-02, T-73] 반려된 사람이 다시 신청할 때, 그 번호를 이미 다른 사람이 쓰고 있으면 막힌다")
    void reapplyIsBlockedWhenNumberIsTaken() {
        long fakerSellerId = insertSeller(insertMember("faker01"), BUSINESS_NUMBER, "REJECTED");
        insertSeller(insertMember("owner01"), BUSINESS_NUMBER, "PENDING");

        // 반려된 사람이 다시 신청: 같은 행을 PENDING으로 되돌린다 (T-73).
        // 이 순간 생성 컬럼이 다시 사업자번호가 되어, 유니크 검사를 다시 받는다.
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE seller SET status = 'PENDING', reject_reason = NULL WHERE seller_id = ?", fakerSellerId))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_seller_active_business_number");
    }

    @Test
    @DisplayName("[E-02] 생성 컬럼은 반려면 NULL, 승인 대기면 사업자번호다")
    void activeBusinessNumberFollowsStatus() {
        long rejected = insertSeller(insertMember("seller01"), "1111111111", "REJECTED");
        long pending = insertSeller(insertMember("seller02"), "2222222222", "PENDING");

        assertThat(activeBusinessNumberOf(rejected)).isNull();
        assertThat(activeBusinessNumberOf(pending)).isEqualTo("2222222222");
    }

    // seller: CHECK
    @Test
    @DisplayName("[POL-26] 사업자번호가 숫자 10자리가 아니면 DB가 거부한다 (ck_seller_business_number)")
    void businessNumberMustBeTenDigits() {
        long memberId = insertMember("seller01");

        assertThatThrownBy(() -> insertSeller(memberId, "12345abcde", "PENDING"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_seller_business_number");
        // 9자리. VARCHAR(10)은 짧은 값을 받아 주므로 CHECK가 막아야 한다
        assertThatThrownBy(() -> insertSeller(memberId, "123456789", "PENDING"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_seller_business_number");
    }

    @Test
    @DisplayName("[FR-SEL-03] 사유 없이(또는 공백만) 반려 상태가 될 수 없다 (ck_seller_reject_reason)")
    void rejectRequiresReason() {
        long memberId = insertMember("seller01");

        assertThatThrownBy(() -> insertSellerRaw(memberId, BUSINESS_NUMBER, "REJECTED", null, null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_seller_reject_reason");
        assertThatThrownBy(() -> insertSellerRaw(memberId, BUSINESS_NUMBER, "REJECTED", "   ", null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_seller_reject_reason");
    }

    @Test
    @DisplayName("[ERD seller] 승인 시각 없이 승인 상태가 될 수 없다 (ck_seller_approved_at)")
    void approvedRequiresApprovedAt() {
        long memberId = insertMember("seller01");

        assertThatThrownBy(() -> insertSellerRaw(memberId, BUSINESS_NUMBER, "APPROVED", null, null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_seller_approved_at");
    }

    @Test
    @DisplayName("[상태 전이표] 정해진 상태가 아니면 DB가 거부한다 (ck_seller_status)")
    void unknownStatusIsRejected() {
        long memberId = insertMember("seller01");

        // APPROVED를 APPROVE로 잘못 쓴 경우
        assertThatThrownBy(() -> insertSellerRaw(memberId, BUSINESS_NUMBER, "APPROVE", null, NOW))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_seller_status");
    }

    @Test
    @DisplayName("[ERD seller] 없는 관리자를 승인자로 넣으면 DB가 거부한다 (fk_seller_admin)")
    void reviewerMustBeExistingAdmin() {
        long sellerId = insertSeller(insertMember("seller01"), BUSINESS_NUMBER, "PENDING");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE seller SET reviewed_by = 999999, reviewed_at = ? WHERE seller_id = ?", NOW, sellerId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_seller_admin");
    }

    // seller_account
    @Test
    @DisplayName("[ERD seller_account] 현재 계좌(active_flag = 1)는 판매자마다 하나뿐이다 (uk_seller_account_active)")
    void onlyOneActiveAccount() {
        long sellerId = insertSeller(insertMember("seller01"), BUSINESS_NUMBER, "PENDING");
        insertAccount(sellerId, 1, FAKE_ENC);

        assertThatThrownBy(() -> insertAccount(sellerId, 1, FAKE_ENC))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_seller_account_active");
    }

    @Test
    @DisplayName("[ERD seller_account] 이전 계좌(active_flag = NULL)는 여러 개여도 된다")
    void manyPreviousAccountsAreAllowed() {
        long sellerId = insertSeller(insertMember("seller01"), BUSINESS_NUMBER, "PENDING");
        insertAccount(sellerId, null, FAKE_ENC);
        insertAccount(sellerId, null, FAKE_ENC);
        insertAccount(sellerId, 1, FAKE_ENC);

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM seller_account WHERE seller_id = ?", Integer.class, sellerId);
        assertThat(count).isEqualTo(3);
    }

    @Test
    @DisplayName("[ERD seller_account] active_flag에 0은 넣을 수 없다 (ck_seller_account_active_flag)")
    void activeFlagZeroIsRejected() {
        long sellerId = insertSeller(insertMember("seller01"), BUSINESS_NUMBER, "PENDING");

        assertThatThrownBy(() -> insertAccount(sellerId, 0, FAKE_ENC))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_seller_account_active_flag");
    }

    @Test
    @DisplayName("[POL-37] 암호화하지 않은 계좌번호(30바이트 미만)는 DB가 거부한다 (ck_seller_account_enc_length)")
    void plainAccountNumberIsRejected() {
        long sellerId = insertSeller(insertMember("seller01"), BUSINESS_NUMBER, "PENDING");
        // 암호화를 깜빡하고 계좌번호 원문(13자리)을 바이트로 그대로 넣은 경우
        byte[] plain = "0000000000123".getBytes();

        assertThatThrownBy(() -> insertAccount(sellerId, 1, plain))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_seller_account_enc_length");
    }

    @Test
    @DisplayName("[ERD seller_account] 없는 판매자의 계좌는 DB가 거부한다 (fk_seller_account_seller)")
    void accountOfUnknownSellerIsRejected() {
        assertThatThrownBy(() -> insertAccount(999_999L, 1, FAKE_ENC))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_seller_account_seller");
    }


    // 도우미 메서드
    /** 아이디 회원을 넣고 member_id를 돌려준다. */
    private long insertMember(String loginId) {
        jdbcTemplate.update("""
                INSERT INTO member (login_id, password_hash, nickname, status, created_at, updated_at)
                VALUES (?, ?, '판매자테스트', 'ACTIVE', ?, ?)
                """, loginId, FAKE_HASH, NOW, NOW);
        return lastInsertId();
    }

    /**
     * 상태에 맞는 정상 값으로 판매자를 넣는다.
     * 반려면 사유를, 승인·판매 중지면 승인 시각을 채워서 CHECK에 걸리지 않게 한다.
     */
    private long insertSeller(long memberId, String businessNumber, String status) {
        String rejectReason = "REJECTED".equals(status) ? "사업자번호와 상호가 일치하지 않음" : null;
        String approvedAt = ("APPROVED".equals(status) || "STOPPED".equals(status)) ? NOW : null;
        return insertSellerRaw(memberId, businessNumber, status, rejectReason, approvedAt);
    }

    /** 값을 그대로 넣는다. CHECK를 일부러 어기는 테스트용. */
    private long insertSellerRaw(long memberId, String businessNumber, String status,
                                 String rejectReason, String approvedAt) {
        jdbcTemplate.update("""
                INSERT INTO seller (member_id, business_number, business_name, status,
                                    reject_reason, approved_at, created_at, updated_at)
                VALUES (?, ?, '테스트공방', ?, ?, ?, ?, ?)
                """, memberId, businessNumber, status, rejectReason, approvedAt, NOW, NOW);
        return lastInsertId();
    }

    /** activeFlag는 Integer: null(이전 계좌)을 넣을 수 있게 */
    private void insertAccount(long sellerId, Integer activeFlag, byte[] encrypted) {
        jdbcTemplate.update("""
                INSERT INTO seller_account (seller_id, bank_code, account_number_enc, account_number_masked,
                                            account_holder, active_flag, created_at)
                VALUES (?, '004', ?, '000-***-***123', '홍길동', ?, ?)
                """, sellerId, encrypted, activeFlag, NOW);
    }

    private String activeBusinessNumberOf(long sellerId) {
        return jdbcTemplate.queryForObject(
                "SELECT active_business_number FROM seller WHERE seller_id = ?", String.class, sellerId);
    }

    /** 같은 DB 연결에서 마지막으로 만들어진 AUTO_INCREMENT 값 (@Transactional이라 연결이 같다, AuthTablesTest 주석) */
    private long lastInsertId() {
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }
}