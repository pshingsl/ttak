package com.ttak.seller.service;

import com.ttak.common.crypto.AccountEncryptionProperties;
import com.ttak.common.crypto.AccountNumberCipher;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.time.TestClock;
import com.ttak.seller.domain.Seller;
import com.ttak.seller.domain.SellerAccount;
import com.ttak.seller.domain.SellerStatus;
import com.ttak.seller.dto.SellerApplicationRequest;
import com.ttak.seller.mapper.SellerAccountMapper;
import com.ttak.seller.mapper.SellerMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 신청 서비스의 갈림길을 DB 없이 확인한다.
 * "동시 재신청에서 진 쪽"처럼 실제 DB로는 매번 똑같이 만들기 어려운 경우를 Mock으로 정확히 만든다 (6-3b와 같은 이유).
 */
@ExtendWith(MockitoExtension.class)
class SellerApplicationServiceTest {

    @Mock private SellerMapper sellerMapper;
    @Mock private SellerAccountMapper sellerAccountMapper;

    private SellerApplicationService service;

    @BeforeEach
    void setUp() {
        // 암호화는 진짜 클래스를 쓴다 (테스트용 가짜 키). Mock으로 바꿀 이유가 없을 만큼 빠르고 단순하다
        AccountNumberCipher cipher = new AccountNumberCipher(new AccountEncryptionProperties(1,
                Map.of(1, "dGVzdC1vbmx5LWFjY291bnQta2V5LXYxLTAwMDAwMDA=")));
        service = new SellerApplicationService(sellerMapper, sellerAccountMapper, cipher,
                TestClock.at("2026-12-08T10:00:00"));
    }

    @Test
    @DisplayName("[FR-SEL-08] 승인 대기·승인된 판매자는 다시 신청할 수 없다")
    void cannotApplyTwice() {
        givenExistingSeller(SellerStatus.APPROVED);

        assertErrorCode(ErrorCode.SELLER_ALREADY_APPLIED);
        verify(sellerMapper, never()).reapply(anyLong(), anyString(), anyString(), any());
        verify(sellerAccountMapper, never()).insert(any());
    }

    @Test
    @DisplayName("[T-73] 동시 재신청에서 진 쪽(0행 변경)은 409이고, 계좌는 건드리지 않는다")
    void losingReapplyRaceIsRejected() {
        givenExistingSeller(SellerStatus.REJECTED);
        given(sellerMapper.reapply(anyLong(), anyString(), anyString(), any())).willReturn(0);

        assertErrorCode(ErrorCode.SELLER_ALREADY_APPLIED);
        verify(sellerAccountMapper, never()).deactivateCurrent(anyLong());
        verify(sellerAccountMapper, never()).insert(any());
    }

    @Test
    @DisplayName("[T-73] 재신청은 이전 계좌를 먼저 끄고 새 계좌를 넣는다 (순서가 바뀌면 uk_seller_account_active에 걸림)")
    void reapplyDeactivatesBeforeInsert() {
        givenExistingSeller(SellerStatus.REJECTED);
        given(sellerMapper.reapply(anyLong(), anyString(), anyString(), any())).willReturn(1);

        service.apply(1L, request());

        InOrder order = inOrder(sellerAccountMapper);
        order.verify(sellerAccountMapper).deactivateCurrent(10L);
        order.verify(sellerAccountMapper).insert(any(SellerAccount.class));
    }

    private void givenExistingSeller(SellerStatus status) {
        Seller seller = mock(Seller.class);
        given(seller.getStatus()).willReturn(status);
        given(seller.getSellerId()).willReturn(10L);
        given(sellerMapper.findByMemberId(1L)).willReturn(Optional.of(seller));
    }

    private void assertErrorCode(ErrorCode expected) {
        assertThatThrownBy(() -> service.apply(1L, request()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(expected);
    }

    private static SellerApplicationRequest request() {
        return new SellerApplicationRequest("1234567890", "테스트공방",
                new SellerApplicationRequest.AccountRequest("004", "0000000000123", "홍길동"));
    }
}