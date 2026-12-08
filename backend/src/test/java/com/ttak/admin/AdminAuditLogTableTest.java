package com.ttak.admin;

import com.ttak.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V4 마이그레이션(admin_audit_log)의 제약을 확인한다. */
@IntegrationTest
@Transactional
class AdminAuditLogTableTest {

    private static final String NOW = "2026-12-08 10:00:00";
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