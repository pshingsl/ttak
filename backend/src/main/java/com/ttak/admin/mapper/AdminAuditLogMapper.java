package com.ttak.admin.mapper;

import com.ttak.admin.domain.AdminAuditLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * admin_audit_log 테이블 SQL. SQL은 resources/mapper/admin/AdminAuditLogMapper.xml
 * 추가(insert)만 있다. UPDATE·DELETE 메서드를 만들지 않는다 (POL-36, V4 주석 규칙 2).
 * 조회는 P2 관리자 화면에서 추가한다.
 */
@Mapper
public interface AdminAuditLogMapper {

    /** 관리자 작업과 같은 트랜잭션에서 부른다. 실패하면 작업도 되돌려진다 */
    void insert(AdminAuditLog log);
}