package com.ttak.seller.config;

import com.ttak.seller.controller.CurrentSellerArgumentResolver;
import com.ttak.seller.controller.SellerAccessInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * 판매자 API의 2층 권한 확인 등록 (A-01).
 * WebMvcConfigurer: Spring MVC 설정에 우리 것을 더하는 인터페이스. 여러 개 있어도 모두 적용된다.
 *
 * 경로 규칙: 판매자 API는 반드시 /api/seller/** 아래에 만든다 (api.md 1.1, conventions.md 9장).
 * 신청(/api/seller-applications)은 아직 판매자가 아닌 회원이 쓰므로 이 경로 밖이다.
 *   "/api/seller/**"는 "/api/seller-applications"와 겹치지 않는다 (/api/seller/ 다음에 오는 경로만).
 */
@Configuration
@RequiredArgsConstructor
public class SellerWebConfig implements WebMvcConfigurer {

    private final SellerAccessInterceptor sellerAccessInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(sellerAccessInterceptor).addPathPatterns("/api/seller/**");
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CurrentSellerArgumentResolver());
    }
}