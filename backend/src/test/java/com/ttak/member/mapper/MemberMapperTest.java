package com.ttak.member.mapper;

import com.ttak.IntegrationTest;
import com.ttak.member.domain.Member;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * MemberMapper.xml의 SQL이 실제 MySQL에서 맞게 동작하는지 확인한다.
 *
 * 저장한 값은 매퍼가 아니라 JdbcTemplate으로 직접 읽어서 확인한다.
 * 같은 매퍼로 저장하고 읽으면, 저장과 읽기가 같은 방향으로 틀렸을 때(예: 컬럼 두 개를 서로 바꿔 씀) 잡지 못하기 때문이다.
 */
@IntegrationTest
@Transactional
class MemberMapperTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";

    @Autowired
    private MemberMapper memberMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("[FR-AUTH-06] 저장하면 DB가 만든 member_id가 객체에 채워진다")
    void insertAssignsGeneratedId() {
        Member member = Member.signUpWithLoginId("testuser01", HASH, "테스트회원", NOW);

        memberMapper.insert(member);

        assertThat(member.getMemberId()).isNotNull().isPositive();
    }

    @Test
    @DisplayName("[ERD member] 저장한 값이 각 컬럼에 정확히 들어간다")
    void insertSavesEveryColumn() {
        Member member = Member.signUpWithLoginId("testuser01", HASH, "테스트회원", NOW);
        memberMapper.insert(member);

        // queryForMap: 결과 한 줄을 {컬럼 이름: 값} 맵으로 받는다
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT kakao_id, login_id, password_hash, nickname, email, status, created_at, updated_at "
                        + "FROM member WHERE member_id = ?", member.getMemberId());

        assertThat(row.get("kakao_id")).isNull();
        assertThat(row.get("login_id")).isEqualTo("testuser01");
        assertThat(row.get("password_hash")).isEqualTo(HASH);
        assertThat(row.get("nickname")).isEqualTo("테스트회원");
        assertThat(row.get("email")).isNull();
        assertThat(row.get("status")).isEqualTo("ACTIVE");          // enum이 이름 그대로 저장됨
        assertThat(row.get("created_at")).isEqualTo(NOW);           // MySQL 드라이버는 DATETIME을 LocalDateTime으로 돌려줌
        assertThat(row.get("updated_at")).isEqualTo(NOW);
    }

    @Test
    @DisplayName("[FR-AUTH-06] 가입한 아이디는 있다고, 없는 아이디는 없다고 답한다")
    void existsByLoginId() {
        memberMapper.insert(Member.signUpWithLoginId("testuser01", HASH, "테스트회원", NOW));

        assertThat(memberMapper.existsByLoginId("testuser01")).isTrue();
        assertThat(memberMapper.existsByLoginId("nobody")).isFalse();
    }

    @Test
    @DisplayName("[FR-AUTH-06] 아이디 확인은 대소문자를 구분하지 않는다 (DB 유니크 제약과 같은 기준)")
    void existsByLoginIdIgnoresCase() {
        // 중복 확인 API가 "없음"이라고 했는데 가입에서 "중복"으로 막히면 사용자가 헷갈린다.
        // 그래서 확인 기준이 DB 유니크 제약과 같아야 한다.
        memberMapper.insert(Member.signUpWithLoginId("testuser01", HASH, "테스트회원", NOW));

        assertThat(memberMapper.existsByLoginId("TestUser01")).isTrue();
    }

    @Test
    @DisplayName("[ERD uk_member_login_id] 같은 아이디를 두 번 저장하면 DuplicateKeyException이 난다")
    void duplicateLoginIdThrows() {
        memberMapper.insert(Member.signUpWithLoginId("testuser01", HASH, "테스트회원", NOW));

        assertThatThrownBy(() -> memberMapper.insert(Member.signUpWithLoginId("testuser01", HASH, "다른회원", NOW)))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_member_login_id");
    }
}