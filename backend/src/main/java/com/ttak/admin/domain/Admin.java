package com.ttak.admin.domain;

import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Objects;

@Getter
public class Admin {
    private Long adminId;
    private String loginId;
    private String passwordHash;
    private String name;
    private LocalDateTime createdAt;

    private Admin() {
    }

    /** 서버 시작 때 관리자 계정을 만든다 (AdminAccountInitializer). 회원가입으로는 만들 수 없다 (FR-AUTH-04). */
    public static Admin create(String loginId, String passwordHash, String name, LocalDateTime now) {
        Admin admin = new Admin();
        admin.loginId = requireText(loginId, "loginId", 50);          // DB VARCHAR(50)
        admin.passwordHash = requireText(passwordHash, "passwordHash", 100);
        admin.name = requireText(name, "name", 50);
        admin.createdAt = Objects.requireNonNull(now, "now");
        return admin;
    }

    private static String requireText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + "는 비어 있을 수 없습니다");
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + "는 " + maxLength + "자를 넘을 수 없습니다");
        }
        return value;
    }
}
