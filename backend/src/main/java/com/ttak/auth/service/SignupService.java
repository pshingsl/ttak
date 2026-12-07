package com.ttak.auth.service;


import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.dto.SignupResponse;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.member.domain.Member;
import com.ttak.member.mapper.MemberMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 아이디·비밀번호 회원가입 (FR-AUTH-06).
 *
 * @RequiredArgsConstructor: final 필드를 받는 생성자를 Lombok이 만들어 준다.
 * Spring은 생성자가 하나뿐이면 그 생성자로 빈을 주입한다 (생성자 주입). @Autowired가 필요 없다.
 */
@Service
@RequiredArgsConstructor
public class SignupService {
    private final MemberMapper memberMapper;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    /**
     * 회원가입.
     *
     * [중복 아이디를 두 번 막는 이유]
     * 1) existsByLoginId: 대부분의 중복을 미리 걸러, 비싼 BCrypt 해시(약 0.1초)를 하지 않게 한다.
     * 2) DB 유니크 제약(uk_member_login_id): 1)을 통과한 뒤 다른 사람이 먼저 같은 아이디로 가입하면,
     *    INSERT에서 DuplicateKeyException이 난다. GlobalExceptionHandler가 제약 이름을 보고 409로 바꾼다.
     *    1)만 있으면 동시에 가입한 두 사람이 모두 "없음"을 보고 둘 다 저장한다. 그래서 2)가 마지막 방어선이다.
     *
     * [알고 받아들이는 점]
     * @Transactional은 메서드가 시작할 때 DB 연결을 하나 빌려서 끝날 때 돌려준다.
     * 그래서 BCrypt 해시를 하는 0.1초 동안도 연결을 붙잡고 있다 (연결은 최대 10개, application.yml).
     * 회원가입은 자주 일어나지 않아서 받아들인다. 로그인(6-5)은 훨씬 자주 일어나서 그때 다시 따진다.
     */
    @Transactional
    public SignupResponse signup(SignupRequest request) {
        if(memberMapper.existsByLoginId(request.loginId())) {
            throw new BusinessException(ErrorCode.LOGIN_ID_DUPLICATED);
        }

        String passwordHash  = passwordEncoder.encode(request.password());
        Member member = Member.signUpWithLoginId(request.loginId(), passwordHash, request.nickname(), LocalDateTime.now(clock));

        memberMapper.insert(member);

        return new SignupResponse(member.getMemberId());
    }


    /**
     * 아이디가 이미 있는지 (api.md 4.1-2).
     * readOnly = true: 읽기만 한다는 표시. 실수로 쓰기 SQL이 들어가면 MySQL이 거부하고, 일부 최적화가 적용된다.
     */
    @Transactional(readOnly = true)
    public boolean isLoginIdTaken(String loginId) {
        return  memberMapper.existsByLoginId(loginId);
    }
}
