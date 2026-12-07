package com.ttak.admin.service;

import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.common.time.TestClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AdminAccountInitializerTest {

    @Mock private AdminMapper adminMapper;
    @Mock private PasswordEncoder passwordEncoder;

    private final TestClock clock = TestClock.at("2026-12-08T10:00:00");

    @Test
    @DisplayName("[16장] 설정이 없으면 DB를 보지도 않고 넘어간다")
    void skipsWhenNotConfigured() {
        initializer(new AdminBootstrapProperties("", "", null)).run(null);

        verify(adminMapper, never()).findByLoginId(any());
        verify(adminMapper, never()).insert(any());
    }

    @Test
    @DisplayName("[FR-AUTH-04] 관리자가 없으면 BCrypt 해시로 만든다")
    void createsWhenAbsent() {
        given(adminMapper.findByLoginId("admin01")).willReturn(Optional.empty());
        given(passwordEncoder.encode("admin-password-123")).willReturn("$2a$10$hash");

        initializer(new AdminBootstrapProperties("admin01", "admin-password-123", "관리자")).run(null);

        ArgumentCaptor<Admin> captor = ArgumentCaptor.forClass(Admin.class);
        verify(adminMapper).insert(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("$2a$10$hash");   // 원문이 아니라 해시
        assertThat(captor.getValue().getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 8, 10, 0));
    }

    @Test
    @DisplayName("[16장] 이미 있으면 아무것도 바꾸지 않는다 (바꾼 비밀번호가 재시작 때 되돌아가지 않게)")
    void doesNothingWhenExists() {
        given(adminMapper.findByLoginId("admin01")).willReturn(Optional.of(mock(Admin.class)));

        initializer(new AdminBootstrapProperties("admin01", "admin-password-123", "관리자")).run(null);

        verify(adminMapper, never()).insert(any());
        verify(passwordEncoder, never()).encode(any());
    }

    private AdminAccountInitializer initializer(AdminBootstrapProperties properties) {
        return new AdminAccountInitializer(properties, adminMapper, passwordEncoder, clock);
    }
}