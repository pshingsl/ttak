package com.ttak.common.sql;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LikeEscaperTest {

    @Test
    @DisplayName("[A-03] %, _ 앞에 역슬래시를 붙인다")
    void escapesWildcards() {
        assertThat(LikeEscaper.escape("50%")).isEqualTo("50\\%");
        assertThat(LikeEscaper.escape("a_b")).isEqualTo("a\\_b");
    }

    @Test
    @DisplayName("[A-03] 역슬래시를 먼저 바꾼다 (나중에 바꾸면 앞에서 붙인 것까지 두 번 바뀜)")
    void escapesBackslashFirst() {
        // 입력: \%   →  \\ 와 \% 로 각각 바뀌어 \\\%
        assertThat(LikeEscaper.escape("\\%")).isEqualTo("\\\\\\%");
    }

    @Test
    @DisplayName("[A-03] 특별한 글자가 없으면 그대로, null은 null")
    void plainAndNull() {
        assertThat(LikeEscaper.escape("수제 지갑")).isEqualTo("수제 지갑");
        assertThat(LikeEscaper.escape(null)).isNull();
    }
}