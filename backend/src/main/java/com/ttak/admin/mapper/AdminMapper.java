package com.ttak.admin.mapper;

import com.ttak.admin.domain.Admin;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

@Mapper
public interface AdminMapper {

    void insert(Admin admin);

    Optional<Admin> findByLoginId(@Param("loginId") String loginId);
}
