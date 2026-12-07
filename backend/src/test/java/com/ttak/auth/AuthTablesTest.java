package com.ttak.auth;

import com.ttak.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatNoException;

/**
 * V2 마이그레이션의 DB 제약이 정말 잘못된 데이터를 막는지 확인한다.
 *
 * [왜 DB 제약을 테스트하나]
 * 코드에서 검사를 빠뜨려도 DB가 마지막으로 막아 주는 게 제약의 역할이다 (ERD 0장).
 * 그런데 SQL에 오타가 있으면(예: CHECK 조건을 반대로 씀) 제약이 있어도 아무것도 안 막는다.
 * 그래서 "막아야 할 데이터를 넣어 보고, 정말 막히는지" 직접 확인한다.
 *
 * [어떻게 테스트하나]
 * - @SpringBootTest + TestcontainersConfiguration: Docker로 진짜 MySQL 8.0.42를 띄우고,
 *   서버가 켜질 때 Flyway가 V1, V2를 실행해서 테이블을 만든다.
 * - JdbcTemplate: SQL을 직접 실행하는 Spring 도구. 아직 매퍼가 없어서 이걸로 INSERT한다.
 * - @Transactional: 테스트 메서드가 끝나면 넣은 데이터를 모두 되돌린다(롤백).
 *   그래서 테스트끼리 데이터가 섞이지 않고, 같은 아이디를 여러 테스트에서 써도 된다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AuthTablesTest {

    /** 시각은 아무 값이나 고정해서 넣는다. 이 테스트는 시각이 아니라 제약을 본다. */
    private static final String NOW = "2026-12-06 10:00:00";

    /** BCrypt 해시처럼 생긴 가짜 값. 진짜 해시일 필요는 없다 (DB는 내용을 검사하지 않음). */
    private static final String FAKE_HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // =================================================================
    // member
    // =================================================================

    @Test
    @DisplayName("[ERD member] 카카오 번호만 있는 회원은 저장된다")
    void kakaoOnlyMemberIsSaved() {
        // when: 카카오 번호만 있고, 아이디·비밀번호는 없음
        insertMember("1001", null, null);

        // then: 1행이 들어갔는지 센다
        assertThat(countMembers()).isEqualTo(1);
    }

    @Test
    @DisplayName("[ERD member] 아이디와 비밀번호 해시가 있는 회원은 저장된다")
    void loginIdMemberIsSaved() {
        insertMember(null, "testuser01", FAKE_HASH);

        assertThat(countMembers()).isEqualTo(1);
    }

    @Test
    @DisplayName("[ERD member] 로그인 방법이 하나도 없는 회원은 DB가 거부한다 (ck_member_login_method)")
    void memberWithoutLoginMethodIsRejected() {
        // 카카오 번호도, 아이디도 없음 → 이 회원은 영원히 로그인할 수 없다
        assertThatThrownBy(() -> insertMember(null, null, null))
                // 오류 메시지에 제약 이름이 나오는지까지 확인한다.
                // 이름이 나와야 "어떤 규칙이 막았는지" 로그만 보고 알 수 있다 (conventions.md 18장).
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_member_login_method");
    }

    @Test
    @DisplayName("[ERD member] 아이디는 있는데 비밀번호 해시가 없는 회원은 DB가 거부한다 (ck_member_password)")
    void loginIdWithoutPasswordIsRejected() {
        assertThatThrownBy(() -> insertMember(null, "testuser01", null))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("ck_member_password");
    }

    @Test
    @DisplayName("[ERD member] 같은 아이디로 두 번 가입하면 DB가 거부한다 (uk_member_login_id)")
    void duplicateLoginIdIsRejected() {
        insertMember(null, "testuser01", FAKE_HASH);

        // DuplicateKeyException: Spring이 MySQL의 "중복 키" 오류(1062번)를 바꿔 준 예외.
        // GlobalExceptionHandler는 이 예외의 부모(DataIntegrityViolationException)를 잡는다.
        assertThatThrownBy(() -> insertMember(null, "testuser01", FAKE_HASH))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_member_login_id");
    }

    @Test
    @DisplayName("[ERD member] 아이디는 대소문자를 구분하지 않아서 'TestUser01'도 중복으로 막힌다")
    void loginIdIsCaseInsensitive() {
        // 테이블의 COLLATE(utf8mb4_0900_ai_ci)의 ci = case insensitive(대소문자 무시) 때문이다.
        // 이게 없으면 'testuser01'과 'TestUser01'이 다른 사람이 되어, 화면에서 보면 같은 아이디가 둘 생긴다.
        insertMember(null, "testuser01", FAKE_HASH);

        assertThatThrownBy(() -> insertMember(null, "TestUser01", FAKE_HASH))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    @DisplayName("[ERD member] 아이디가 없는(NULL) 회원은 여러 명이어도 된다 (UNIQUE는 NULL끼리 중복으로 보지 않음)")
    void manyMembersWithoutLoginIdAreAllowed() {
        // 카카오 회원 두 명. 둘 다 login_id가 NULL이지만 UNIQUE에 걸리지 않아야 한다.
        insertMember("1001", null, null);
        insertMember("1002", null, null);

        assertThat(countMembers()).isEqualTo(2);
    }

    // =================================================================
    // admin
    // =================================================================

    @Test
    @DisplayName("[ERD admin] 같은 관리자 아이디는 두 번 저장되지 않는다 (uk_admin_login_id)")
    void duplicateAdminLoginIdIsRejected() {
        insertAdmin("admin01");

        assertThatThrownBy(() -> insertAdmin("admin01"))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_admin_login_id");
    }

    // =================================================================
    // refresh_token
    // =================================================================

    @Test
    @DisplayName("[ERD refresh_token] 있는 회원의 토큰은 저장된다")
    void refreshTokenOfExistingMemberIsSaved() {
        long memberId = insertMemberAndGetId("1001");

        assertThatNoException().isThrownBy(() -> insertRefreshToken(memberId, "a".repeat(64)));
    }

    @Test
    @DisplayName("[ERD refresh_token] 없는 회원의 토큰은 DB가 거부한다 (fk_refresh_token_member)")
    void refreshTokenOfUnknownMemberIsRejected() {
        // 999999번 회원은 없다 → 외래 키가 막아야 한다
        assertThatThrownBy(() -> insertRefreshToken(999_999L, "a".repeat(64)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_refresh_token_member");
    }

    @Test
    @DisplayName("[ERD refresh_token] 같은 토큰 해시는 두 번 저장되지 않는다 (uk_refresh_token_hash)")
    void duplicateTokenHashIsRejected() {
        long memberId = insertMemberAndGetId("1001");
        insertRefreshToken(memberId, "a".repeat(64));

        assertThatThrownBy(() -> insertRefreshToken(memberId, "a".repeat(64)))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_refresh_token_hash");
    }

    // =================================================================
    // 도우미 메서드: 테스트마다 반복되는 INSERT를 한 곳에 모은다
    // =================================================================

    /** 회원 한 명을 넣는다. 확인하려는 세 컬럼만 바꿔 가며 쓰고, 나머지는 정상 값으로 채운다. */
    private void insertMember(String kakaoId, String loginId, String passwordHash) {
        // """ ... """ 는 Java 15부터 쓸 수 있는 여러 줄 문자열(텍스트 블록)이다.
        // ? 자리에 뒤의 값들이 순서대로 들어간다. 값을 문자열로 이어 붙이지 않으니 SQL 인젝션이 생기지 않는다.
        jdbcTemplate.update("""
                INSERT INTO member (kakao_id, login_id, password_hash, nickname, status, created_at, updated_at)
                VALUES (?, ?, ?, '테스트회원', 'ACTIVE', ?, ?)
                """, kakaoId, loginId, passwordHash, NOW, NOW);
    }

    /** 카카오 회원을 넣고, DB가 만들어 준 member_id를 돌려준다. */
    private long insertMemberAndGetId(String kakaoId) {
        insertMember(kakaoId, null, null);
        // LAST_INSERT_ID(): 같은 DB 연결에서 마지막으로 AUTO_INCREMENT로 만들어진 값.
        // @Transactional 덕분에 테스트 하나는 같은 연결을 계속 써서 이 값이 정확하다.
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void insertAdmin(String loginId) {
        jdbcTemplate.update("""
                INSERT INTO admin (login_id, password_hash, name, created_at)
                VALUES (?, ?, '테스트관리자', ?)
                """, loginId, FAKE_HASH, NOW);
    }

    private void insertRefreshToken(long memberId, String tokenHash) {
        jdbcTemplate.update("""
                INSERT INTO refresh_token (member_id, token_hash, family_id, expires_at, created_at)
                VALUES (?, ?, '550e8400-e29b-41d4-a716-446655440000', '2026-12-20 10:00:00', ?)
                """, memberId, tokenHash, NOW);
    }

    private int countMembers() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM member", Integer.class);
    }
}