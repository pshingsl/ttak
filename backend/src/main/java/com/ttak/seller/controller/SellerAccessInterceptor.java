package com.ttak.seller.controller;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.security.AuthUser;
import com.ttak.seller.domain.Seller;
import com.ttak.seller.domain.SellerStatus;
import com.ttak.seller.mapper.SellerMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 판매자 API(/api/seller/**)는 승인된 판매자만 (A-01, S-05, api.md 1.2).
 *
 * [권한을 두 층으로 나눈 이유]
 * 1층 Security: 토큰만 보고 알 수 있는 것 (회원인가, 관리자인가). /api/**는 MEMBER만.
 * 2층 여기:     DB를 봐야 아는 것 (승인된 판매자인가).
 * 판매자 여부를 토큰에 넣으면, 승인 직후에는 토큰을 다시 받을 때까지 판매자 API를 못 쓰고,
 * 판매 중지·탈퇴 후에도 토큰이 만료될 때까지(최대 30분) 판매자 API를 쓴다 (A-01). 그래서 요청마다 DB를 본다.
 * 비용: member_id 유니크 인덱스로 한 행 조회 (1ms 안팎).
 *
 * [인터셉터 기초]
 * HandlerInterceptor.preHandle은 컨트롤러 메서드가 실행되기 직전에 불린다.
 * true를 돌려주면 컨트롤러로 가고, 예외를 던지면 컨트롤러는 실행되지 않는다.
 * 여기서 던진 BusinessException은 GlobalExceptionHandler가 받아서 다른 에러와 같은 형식(API 1.3)으로 응답한다.
 * (Security 필터에서 던진 예외와 달리, 인터셉터는 Spring MVC 안이라 @ExceptionHandler가 그대로 동작한다)
 *
 * [확인한 sellerId를 요청에 저장하는 이유]
 * 컨트롤러도 sellerId가 필요하다 (내 상품만 다루기). 같은 조회를 컨트롤러·서비스에서 또 하지 않게,
 * 요청 속성(request attribute)에 넣어 두고 @CurrentSeller가 꺼내 쓴다. 요청 속성은 그 요청이 끝나면 사라진다.
 */
@Component
@RequiredArgsConstructor
public class SellerAccessInterceptor implements HandlerInterceptor {

    /** 요청 속성 이름. 다른 속성과 겹치지 않게 클래스 이름을 앞에 붙인다 */
    static final String SELLER_ID_ATTRIBUTE = SellerAccessInterceptor.class.getName() + ".sellerId";

    private final SellerMapper sellerMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 컨트롤러 메서드가 아닌 경우(없는 주소 → 404 처리기 등)는 확인하지 않는다.
        // 확인하면 승인 안 된 사람이 없는 주소를 부를 때 404 대신 403이 나가서 헷갈린다.
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }

        long memberId = currentMemberId();

        Seller seller = sellerMapper.findByMemberId(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SELLER_NOT_APPROVED,
                        "memberId=" + memberId + ", 판매자 신청 없음"));

        // 승인(APPROVED)만 통과. 대기·반려·판매 중지·탈퇴는 모두 막는다 (state-machines.md: APPROVED가 아니면 SELLER_NOT_APPROVED)
        // 판매 중지(STOPPED) 판매자의 정산 조회 허용은 판매 중지 기능(P2)에서 정한다 (7-5 약점 2)
        if (seller.getStatus() != SellerStatus.APPROVED) {
            throw new BusinessException(ErrorCode.SELLER_NOT_APPROVED,
                    "sellerId=" + seller.getSellerId() + ", status=" + seller.getStatus());
        }

        request.setAttribute(SELLER_ID_ATTRIBUTE, seller.getSellerId());
        return true;
    }

    /**
     * Security가 넣어 둔 로그인한 사람. /api/**는 Security가 MEMBER만 통과시키므로 여기는 항상 회원이다.
     * 그래도 설정이 바뀌어 비어 있으면 "로그인 필요"로 막는다 (통과시키는 쪽으로 실수하지 않게).
     */
    private static long currentMemberId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthUser user)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "판매자 API에 로그인 정보 없음");
        }
        return user.id();
    }
}