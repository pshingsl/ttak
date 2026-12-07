package com.ttak.member.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.LocalDateTime;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemberTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 10, 0);
    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";

    @Test
    @DisplayName("[FR-AUTH-06] 아이디로 가입한 회원은 정상 상태이고, 카카오 번호는 없고, 가입 시각이 기록된다")
    void signUpWithLoginId() {
        Member member = Member.signUpWithLoginId("testuser01", HASH, "테스트회원", NOW);

        assertThat(member.getMemberId()).isNull();             // 저장 전이라 아직 없음
        assertThat(member.getLoginId()).isEqualTo("testuser01");
        assertThat(member.getPasswordHash()).isEqualTo(HASH);
        assertThat(member.getKakaoId()).isNull();
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.getCreatedAt()).isEqualTo(NOW);
        assertThat(member.getUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("[ERD member] 닉네임이 DB 컬럼 길이(50자)를 넘으면 만들 수 없다 (DTO를 거치지 않는 카카오 가입 대비)")
    void tooLongNicknameIsRejected() {
        assertThatThrownBy(() -> Member.signUpWithLoginId("testuser01", HASH, "가".repeat(51), NOW))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nickname");
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    @DisplayName("[ERD ck_member_password] 비밀번호 해시가 비어 있으면 만들 수 없다")
    void blankPasswordHashIsRejected(String passwordHash) {
        assertThatThrownBy(() -> Member.signUpWithLoginId("testuser01", passwordHash, "테스트회원", NOW))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("passwordHash");
    }

    @Test
    @DisplayName("[ERD ck_member_login_method] 아이디가 비어 있으면 만들 수 없다")
    void blankLoginIdIsRejected() {
        assertThatThrownBy(() -> Member.signUpWithLoginId(" ", HASH, "테스트회원", NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[10장] toString()에 비밀번호 해시가 들어가지 않는다 (누가 @ToString이나 @Data를 붙이면 실패)")
    void toStringDoesNotExposePasswordHash() {
        Member member = Member.signUpWithLoginId("testuser01", HASH, "테스트회원", NOW);

        assertThat(member.toString()).doesNotContain(HASH);
    }
}