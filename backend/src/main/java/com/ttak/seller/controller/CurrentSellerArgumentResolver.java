package com.ttak.seller.controller;

import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * @CurrentSeller long sellerId 파라미터에 값을 넣는다.
 *
 * [HandlerMethodArgumentResolver 기초]
 * Spring이 컨트롤러 메서드를 부르기 전에, 파라미터마다 "이 파라미터를 처리할 수 있는 리졸버"를 찾아 값을 받는다.
 * @RequestBody, @PathVariable도 이런 리졸버가 처리한다. 우리는 @CurrentSeller용을 하나 더 만든 것이다.
 *
 * [값이 없으면 500인 이유]
 * 값이 없다 = SellerAccessInterceptor가 실행되지 않았다 = /api/seller/** 밖에서 @CurrentSeller를 썼다.
 * 판매자 확인 없이 판매자 API를 만든 실수라서, 조용히 넘어가지 않고 크게 실패하게 한다.
 * 테스트에서 바로 드러나므로 배포 전에 잡힌다 (7-5 약점 1).
 *
 * @Component가 아니다: SellerWebConfig에서 new로 만들어 등록한다 (상태가 없어서 빈일 필요가 없음).
 */
public class CurrentSellerArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        Class<?> type = parameter.getParameterType();
        return parameter.hasParameterAnnotation(CurrentSeller.class)
                && (type == long.class || type == Long.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                  NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Object sellerId = webRequest.getAttribute(SellerAccessInterceptor.SELLER_ID_ATTRIBUTE,
                RequestAttributes.SCOPE_REQUEST);
        if (sellerId == null) {
            throw new IllegalStateException("@CurrentSeller는 /api/seller/** 경로에서만 쓸 수 있습니다: "
                    + parameter.getExecutable().toGenericString());
        }
        return sellerId;
    }
}