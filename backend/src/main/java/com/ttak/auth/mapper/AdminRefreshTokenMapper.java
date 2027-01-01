package com.ttak.auth.mapper;

import com.ttak.auth.domain.AdminRefreshToken;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * admin_refresh_token 테이블 SQL. SQL은 resources/mapper/auth/AdminRefreshTokenMapper.xml에 있다.
 * 회원 것(RefreshTokenMapper)과 모양이 같다. 상태를 바꾸는 UPDATE는 지금 상태를 조건에 넣고 바뀐 행 수를 돌려준다.
 */
@Mapper
public interface AdminRefreshTokenMapper {

    /** 저장. 저장 후 adminRefreshTokenId가 채워진다 */
    void insert(AdminRefreshToken token);

    /** 해시로 찾는다. 없으면 빈 Optional */
    Optional<AdminRefreshToken> findByTokenHash(@Param("tokenHash") String tokenHash);

    /** "교체됨"으로 표시. 아직 정상인 토큰만 바뀐다. 0이면 그사이 다른 요청이 먼저 교체했거나 무효화됨 */
    int markReplaced(@Param("adminRefreshTokenId") long adminRefreshTokenId, @Param("now") LocalDateTime now);

    /** 같은 로그인 묶음의 토큰을 모두 무효화 (재사용 탐지, 로그아웃). 무효화한 행 수 */
    int revokeFamily(@Param("familyId") String familyId, @Param("now") LocalDateTime now);
}