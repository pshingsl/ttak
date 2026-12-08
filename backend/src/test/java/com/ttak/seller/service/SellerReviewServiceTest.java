package com.ttak.seller.service;

import com.ttak.admin.domain.AdminActionType;
import com.ttak.admin.domain.AdminAuditLog;
import com.ttak.admin.mapper.AdminAuditLogMapper;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.time.TestClock;
import com.ttak.seller.mapper.SellerMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class SellerReviewServiceTest {

    @Mock private SellerMapper sellerMapper;
    @Mock private AdminAuditLogMapper adminAuditLogMapper;

    private SellerReviewService service;

    @BeforeEach
    void setUp() {
        service = new SellerReviewService(sellerMapper, adminAuditLogMapper, TestClock.at("2026-12-08T10:00:00"));
    }

    @Test
    @DisplayName("[FR-SEL-03] 승인하면 PENDING → APPROVED 기록을 남긴다")
    void approveWritesAuditLog() {
        given(sellerMapper.approve(eq(10L), eq(1L), any())).willReturn(1);

        service.approve(1L, 10L);

        ArgumentCaptor<AdminAuditLog> captor = ArgumentCaptor.forClass(AdminAuditLog.class);
        verify(adminAuditLogMapper).insert(captor.capture());
        assertThat(captor.getValue().getActionType()).isEqualTo(AdminActionType.SELLER_APPROVE);
        assertThat(captor.getValue().getAdminId()).isEqualTo(1L);
        assertThat(captor.getValue().getTargetId()).isEqualTo(10L);
    }

    @Test
    @DisplayName("[API 4.4] 없는 판매자는 404, 기록을 남기지 않는다")
    void unknownSellerIsNotFound() {
        given(sellerMapper.approve(eq(99L), eq(1L), any())).willReturn(0);
        given(sellerMapper.existsById(99L)).willReturn(false);

        assertThatThrownBy(() -> service.approve(1L, 99L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SELLER_NOT_FOUND);
        verify(adminAuditLogMapper, never()).insert(any());
    }

    @Test
    @DisplayName("[API 4.4] 이미 처리된 신청은 409, 기록을 남기지 않는다 (동시에 누른 관리자 중 진 쪽)")
    void alreadyReviewedIsNotPending() {
        given(sellerMapper.reject(eq(10L), eq(1L), eq("사유"), any())).willReturn(0);
        given(sellerMapper.existsById(10L)).willReturn(true);

        assertThatThrownBy(() -> service.reject(1L, 10L, "사유"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.SELLER_NOT_PENDING);
        verify(adminAuditLogMapper, never()).insert(any());
    }

    @Test
    @DisplayName("[POL-36] 기록 저장이 실패하면 예외가 밖으로 나간다 (삼키지 않음 → 승인도 롤백)")
    void auditFailurePropagates() {
        given(sellerMapper.approve(eq(10L), eq(1L), any())).willReturn(1);
        willThrow(new RuntimeException("기록 실패")).given(adminAuditLogMapper).insert(any());

        assertThatThrownBy(() -> service.approve(1L, 10L)).hasMessage("기록 실패");
    }
}