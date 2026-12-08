package com.ttak.seller.controller;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.UserType;
import com.ttak.seller.domain.Seller;
import com.ttak.seller.domain.SellerStatus;
import com.ttak.seller.mapper.SellerMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class SellerAccessInterceptorTest {

    private static final long MEMBER_ID = 1L;

    @Mock private SellerMapper sellerMapper;

    private SellerAccessInterceptor interceptor;
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    /** 컨트롤러 메서드처럼 보이는 가짜 handler */
    private final HandlerMethod handler = mock(HandlerMethod.class);

    @BeforeEach
    void setUp() {
        interceptor = new SellerAccessInterceptor(sellerMapper);
        // JWT 필터가 하는 일을 흉내: 로그인한 회원 1번
        AuthUser user = new AuthUser(MEMBER_ID, UserType.MEMBER);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.authorities()));
    }

    /** SecurityContextHolder는 스레드에 붙어 있어서, 지우지 않으면 다음 테스트로 새어 나간다 */
    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("[A-01] 승인된 판매자는 통과하고, sellerId가 요청에 저장된다")
    void approvedSellerPasses() {
        givenSeller(SellerStatus.APPROVED);

        assertThat(interceptor.preHandle(request, response, handler)).isTrue();
        assertThat(request.getAttribute(SellerAccessInterceptor.SELLER_ID_ATTRIBUTE)).isEqualTo(10L);
    }

    /** @EnumSource: APPROVED를 뺀 나머지 상태마다 한 번씩 돌린다 */
    @ParameterizedTest
    @EnumSource(value = SellerStatus.class, names = "APPROVED", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("[A-01, S-05] 승인 외의 상태(대기·반려·중지·탈퇴)는 SELLER_NOT_APPROVED")
    void notApprovedIsRejected(SellerStatus status) {
        givenSeller(status);

        assertNotApproved();
        assertThat(request.getAttribute(SellerAccessInterceptor.SELLER_ID_ATTRIBUTE)).isNull();
    }

    @Test
    @DisplayName("[A-01] 판매자 신청을 한 적 없는 회원도 SELLER_NOT_APPROVED")
    void memberWithoutApplicationIsRejected() {
        given(sellerMapper.findByMemberId(MEMBER_ID)).willReturn(Optional.empty());

        assertNotApproved();
    }

    @Test
    @DisplayName("[API 1.4] 컨트롤러 메서드가 아니면(없는 주소) 확인하지 않는다 → 403 대신 404가 나가게")
    void nonHandlerMethodIsSkipped() {
        assertThat(interceptor.preHandle(request, response, new Object())).isTrue();

        verify(sellerMapper, never()).findByMemberId(anyLong());
    }

    private void givenSeller(SellerStatus status) {
        Seller seller = mock(Seller.class);
        given(seller.getStatus()).willReturn(status);
        given(seller.getSellerId()).willReturn(10L);
        given(sellerMapper.findByMemberId(MEMBER_ID)).willReturn(Optional.of(seller));
    }

    private void assertNotApproved() {
        assertThatThrownBy(() -> interceptor.preHandle(request, response, handler))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SELLER_NOT_APPROVED);
    }
}