package com.ttak.admin.mapper;

import com.ttak.admin.domain.Admin;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

@Mapper
public interface AdminMapper {

    void insert(Admin admin);

    Optional<Admin> findByLoginId(@Param("loginId") String loginId);

    /** 비밀번호 해시를 바꾼다. 서버 시작 때 .env 비밀번호와 다를 때만 (AdminAccountInitializer) */
    void updatePasswordHash(@Param("adminId") long adminId, @Param("passwordHash") String passwordHash);
}
