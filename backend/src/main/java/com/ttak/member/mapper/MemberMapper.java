package com.ttak.member.mapper;

import com.ttak.member.domain.Member;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * member 테이블 SQL. SQL 자체는 resources/mapper/member/MemberMapper.xml에 있다 (conventions.md 7장).
 *
 * [MyBatis 매퍼 기초]
 * 이 인터페이스에는 구현 클래스가 없다. 서버가 켜질 때 MyBatis가 XML을 읽어서 구현을 자동으로 만든다.
 * 연결 규칙: XML의 namespace = 이 인터페이스의 전체 이름, XML의 id = 메서드 이름.
 *
 * @Mapper: Spring이 이 인터페이스를 찾아 빈으로 등록하게 하는 표시. 서비스에서 주입받아 쓸 수 있다.
 *
 * 지금은 6-3에서 쓰는 메서드만 있다. 아이디로 회원 찾기는 로그인(6-5)에서 추가한다.
 */
@Mapper
public interface MemberMapper {
    /**
     * 회원을 저장한다. 저장 후 DB가 만든 member_id가 member 객체에 채워진다.
     * 같은 아이디가 이미 있으면 DuplicateKeyException(uk_member_login_id)이 난다.
     */
    void insert(Member member);

    /**
     * 이 아이디로 가입한 회원이 있는지. 대소문자는 구분하지 않는다 (테이블 COLLATE가 ci라서).
     * @Param: XML에서 #{loginId}로 부를 이름. 파라미터가 하나면 없어도 되지만, 이름이 분명해서 붙인다.
     */
    boolean existsByLoginId(@Param("loginId") String loginId);

    /**
     * 아이디로 회원을 찾는다. 로그인에서 쓴다. 대소문자는 구분하지 않는다 (테이블 COLLATE).
     * Optional: 없으면 Optional.empty(). null을 돌려주지 않아서 "없는 경우"를 잊고 지나칠 수 없다.
     */
    Optional<Member> findByLoginId(@Param("loginId") String loginId);

    /** ID로 회원을 찾는다. 재발급에서 회원 상태를 확인할 때 쓴다. */
    Optional<Member> findById(@Param("memberId") long memberId);

    /** 마지막 로그인 시각을 기록한다. 바뀐 시각이라 updated_at도 함께 바꾼다. */
    void updateLastLoginAt(@Param("memberId") long memberId, @Param("now") LocalDateTime now);
}
