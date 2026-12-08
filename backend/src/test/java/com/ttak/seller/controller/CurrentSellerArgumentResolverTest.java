package com.ttak.seller.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentSellerArgumentResolverTest {

    private final CurrentSellerArgumentResolver resolver = new CurrentSellerArgumentResolver();

    /** 리졸버가 읽을 파라미터를 가진 가짜 컨트롤러 메서드 */
    @SuppressWarnings("unused")
    void sample(@CurrentSeller long sellerId, long notAnnotated) {
    }

    @Test
    @DisplayName("[A-01] @CurrentSeller long 파라미터만 처리한다")
    void supportsOnlyAnnotatedLong() throws Exception {
        assertThat(resolver.supportsParameter(parameter(0))).isTrue();
        assertThat(resolver.supportsParameter(parameter(1))).isFalse();
    }

    @Test
    @DisplayName("[A-01] 인터셉터가 저장한 sellerId를 넣는다")
    void resolvesStoredSellerId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(SellerAccessInterceptor.SELLER_ID_ATTRIBUTE, 10L);

        assertThat(resolver.resolveArgument(parameter(0), null, new ServletWebRequest(request), null)).isEqualTo(10L);
    }

    @Test
    @DisplayName("[7-5 약점 1] /api/seller/** 밖에서 쓰면(저장된 값 없음) 조용히 넘어가지 않고 실패한다")
    void failsLoudlyOutsideSellerPath() throws Exception {
        assertThatThrownBy(() -> resolver.resolveArgument(parameter(0), null,
                new ServletWebRequest(new MockHttpServletRequest()), null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("/api/seller/**");
    }

    private MethodParameter parameter(int index) throws Exception {
        Method method = getClass().getDeclaredMethod("sample", long.class, long.class);
        return new MethodParameter(method, index);
    }
}