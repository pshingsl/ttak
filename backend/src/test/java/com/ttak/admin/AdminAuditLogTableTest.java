package com.ttak.admin;

import com.ttak.IntegrationTest;
import com.ttak.admin.domain.AdminActionType;
import com.ttak.admin.domain.AdminAuditLog;
import com.ttak.admin.domain.AuditTargetType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V4 마이그레이션(admin_audit_log)의 제약을 확인한다. */
@IntegrationTest
@Transactional
class AdminAuditLogTableTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);
    private static final String FAKE_HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";

    @Autowired
    private JdbcTemplate jdbcTemplate;



    @Test
    @DisplayName("[POL-36] 변경 전·후 값을 JSON으로 저장하고 다시 읽을 수 있다")
    void savesJson() {
        long adminId = insertAdmin();

        insertLog(adminId, "{\"status\": \"PENDING\"}", "{\"status\": \"APPROVED\"}");

        // JSON_EXTRACT: JSON 안에서 값을 꺼내는 MySQL 함수. ->> 는 꺼낸 값의 따옴표를 벗긴다
        String after = jdbcTemplate.queryForObject(
                "SELECT after_value ->> '$.status' FROM admin_audit_log WHERE admin_id = ?", String.class, adminId);
        assertThat(after).isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("[POL-36] 올바른 JSON이 아니면 DB가 거부한다")
    void invalidJsonIsRejected() {
        long adminId = insertAdmin();

        assertThatThrownBy(() -> insertLog(adminId, "status=PENDING", null))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @DisplayName("[E-05] 없는 관리자의 기록은 DB가 거부한다 (fk_admin_audit_log_admin)")
    void unknownAdminIsRejected() {
        assertThatThrownBy(() -> insertLog(999_999L, null, null))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_admin_audit_log_admin");
    }

    @Test
    @DisplayName("[E-05] 기록이 있는 관리자는 지울 수 없다 (누가 했는지가 사라지지 않게)")
    void adminWithLogCannotBeDeleted() {
        long adminId = insertAdmin();
        insertLog(adminId, null, null);

        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM admin WHERE admin_id = ?", adminId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_admin_audit_log_admin");
    }

    @Test
    @DisplayName("[7-1 약점 3] 상태 변경 기록은 status 키 하나만 담는다 (다른 값이 끼어들 수 없음)")
    void statusChangedHoldsOnlyStatus() {
        AdminAuditLog log = AdminAuditLog.statusChanged(1L, AdminActionType.SELLER_APPROVE, AuditTargetType.SELLER,
                10L, "PENDING", "APPROVED", null, NOW);

        assertThat(log.getBeforeValue()).containsOnlyKeys("status").containsEntry("status", "PENDING");
        assertThat(log.getAfterValue()).containsOnlyKeys("status").containsEntry("status", "APPROVED");
    }

    @Test
    @DisplayName("[7-1 약점 3] 만든 뒤에 값을 더 넣을 수 없다")
    void valuesAreImmutable() {
        AdminAuditLog log = AdminAuditLog.statusChanged(1L, AdminActionType.SELLER_APPROVE, AuditTargetType.SELLER,
                10L, "PENDING", "APPROVED", null, NOW);

        assertThatThrownBy(() -> log.getAfterValue().put("accountNumber", "0000000000123"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("[ERD] 사유는 500자까지")
    void reasonLength() {
        assertThatThrownBy(() -> AdminAuditLog.statusChanged(1L, AdminActionType.SELLER_REJECT, AuditTargetType.SELLER,
                10L, "PENDING", "REJECTED", "가".repeat(501), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }


    private long insertAdmin() {
        jdbcTemplate.update("""
                INSERT INTO admin (login_id, password_hash, name, created_at)
                VALUES ('auditadmin01', ?, '기록테스트관리자', ?)
                """, FAKE_HASH, NOW);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void insertLog(long adminId, String before, String after) {
        jdbcTemplate.update("""
                INSERT INTO admin_audit_log (admin_id, action_type, target_type, target_id,
                                             before_value, after_value, created_at)
                VALUES (?, 'SELLER_APPROVE', 'SELLER', 10, ?, ?, ?)
                """, adminId, before, after, NOW);
    }
}