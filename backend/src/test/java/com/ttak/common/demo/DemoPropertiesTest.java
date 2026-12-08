package com.ttak.common.demo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DemoPropertiesTest {

    private final DemoProperties properties = new DemoProperties(List.of("demoseller"), 20, List.of(1L, 2L));

    @Test
    @DisplayName("[S-10] 데모 아이디는 대소문자를 구분하지 않고, 카카오 회원(null)은 데모가 아니다")
    void isDemo() {
        assertThat(properties.isDemo("DemoSeller")).isTrue();
        assertThat(properties.isDemo("realseller")).isFalse();
        assertThat(properties.isDemo(null)).isFalse();
    }

    @Test
    @DisplayName("[S-10, 8-4] 데모 판매자의 목록에 있는 상품만 보호한다")
    void protectedOnlyForDemoSeller() {
        assertThat(properties.isProtectedProduct("demoseller", 1L)).isTrue();
        assertThat(properties.isProtectedProduct("demoseller", 3L)).isFalse();   // 목록에 없음
    }

    @Test
    @DisplayName("[8-4 함정] 진짜 판매자의 상품은 ID가 목록에 있어도 보호하지 않는다 (시드 없는 서버의 1번 상품)")
    void realSellerIsNotProtectedEvenWithSameId() {
        assertThat(properties.isProtectedProduct("realseller", 1L)).isFalse();
    }

    @Test
    @DisplayName("[S-10] 목록을 비우면(null) 빈 목록으로 바뀐다 (실서비스 전환)")
    void emptyListsAreAllowed() {
        DemoProperties none = new DemoProperties(null, 20, null);

        assertThat(none.isDemo("demoseller")).isFalse();
        assertThat(none.isProtectedProduct("demoseller", 1L)).isFalse();
    }
}