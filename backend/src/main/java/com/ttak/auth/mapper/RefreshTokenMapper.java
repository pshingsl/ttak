package com.ttak.auth.mapper;

import com.ttak.auth.domain.RefreshToken;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * refresh_token 테이블 SQL. SQL은 resources/mapper/auth/RefreshTokenMapper.xml에 있다.
 *
 * 상태를 바꾸는 UPDATE는 모두 "지금 상태"를 조건에 넣고, 바뀐 행 수를 돌려준다 (conventions.md 7장).
 * 같은 토큰으로 요청 두 개가 동시에 와도 DB가 한쪽만 성공시킨다.
 */
@Mapper
public interface RefreshTokenMapper {

    /** 저장. 저장 후 refreshTokenId가 채워진다. */
    void insert(RefreshToken refreshToken);

    /**
     * 해시로 찾는다. 없으면 빈 Optional.
     * MyBatis는 반환 타입이 Optional이면 결과가 없을 때 Optional.empty()를 돌려준다 (MyBatis 3.5부터).
     */
    Optional<RefreshToken> findByTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * "교체됨"으로 표시한다. 아직 정상인 토큰만 바뀐다.
     * @return 바뀐 행 수. 0이면 그사이 다른 요청이 먼저 교체했거나 무효화된 것이다.
     *
     * 파라미터가 두 개 이상이면 @Param으로 이름을 붙여야 XML에서 #{이름}으로 부를 수 있다.
     */
    int markReplaced(@Param("refreshTokenId") long refreshTokenId, @Param("now") LocalDateTime now);

    /**
     * 같은 로그인 묶음의 토큰을 모두 무효화한다. 재사용 탐지와 로그아웃에서 쓴다.
     * @return 무효화한 행 수
     */
    int revokeFamily(@Param("familyId") String familyId, @Param("now") LocalDateTime now);
}