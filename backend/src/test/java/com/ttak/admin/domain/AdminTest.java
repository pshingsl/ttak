package com.ttak.admin.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Admin 생성 규칙. DB 컬럼 길이(login_id 50, name 50, password_hash 100)를 만들 때 먼저 막는다 (MemberTest와 같은 이유). */
class AdminTest {

    private static final String HASH = "$2a$10$adminhash";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Test
    @DisplayName("[FR-AUTH-04] 정상 값이면 만들어지고, 저장 전이라 adminId는 없다")
    void createsAdmin() {
        Admin admin = Admin.create("admin01", HASH, "관리자", NOW);

        assertThat(admin.getLoginId()).isEqualTo("admin01");
        assertThat(admin.getCreatedAt()).isEqualTo(NOW);
        assertThat(admin.getAdminId()).isNull();
    }

    @Test
    @DisplayName("[ERD admin] 아이디 50자는 되고 51자는 막는다")
    void loginIdLengthBoundary() {
        Admin.create("a".repeat(50), HASH, "관리자", NOW);

        assertThatThrownBy(() -> Admin.create("a".repeat(51), HASH, "관리자", NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[ERD admin] 이름 51자는 막는다")
    void nameTooLong() {
        assertThatThrownBy(() -> Admin.create("admin01", HASH, "가".repeat(51), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[ERD admin] 빈 아이디·해시·이름은 막는다")
    void blankValuesAreRejected() {
        assertThatThrownBy(() -> Admin.create(" ", HASH, "관리자", NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Admin.create("admin01", "", "관리자", NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Admin.create("admin01", HASH, null, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[NFR-SEC-08] 오류 메시지에 비밀번호 해시 값이 들어가지 않는다")
    void errorMessageHidesHash() {
        String longHash = "$2a$10$" + "x".repeat(100);

        assertThatThrownBy(() -> Admin.create("admin01", longHash, "관리자", NOW))
                .hasMessageNotContaining(longHash);
    }
}