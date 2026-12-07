package com.ttak.auth.service;

import com.ttak.auth.dto.LoginRequest;
import com.ttak.auth.dto.TokenResponse;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.PasswordVerifier;
import com.ttak.common.security.UserType;
import com.ttak.member.domain.Member;
import com.ttak.member.mapper.MemberMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 아이디 로그인, 재발급, 로그아웃 (FR-AUTH-02, 03, 06, api.md 4.1, 4.2).
 *
 * [이 클래스에 @Transactional이 없는 이유]
 * 로그인은 BCrypt 비교(약 0.1초)를 한다. 메서드 전체를 트랜잭션으로 묶으면 그 0.1초 동안 DB 연결(최대 10개)을 붙잡는다.
 * 로그인은 회원가입보다 훨씬 자주 일어나서, 동시에 로그인이 몰리면 연결이 모자라 다른 API까지 기다리게 된다.
 * 그래서 DB를 쓰는 일은 각자 짧게 끝내고(매퍼 호출, RefreshTokenService의 메서드), 비교는 그 사이에 한다.
 * (6-3b SignupService에서 "로그인에서 다시 따진다"고 남겨 둔 부분)
 *
 * 받아들이는 점: 마지막 로그인 시각 기록과 Refresh Token 발급이 한 트랜잭션이 아니라서,
 * 둘 사이에 서버가 죽으면 시각만 기록되고 토큰은 없을 수 있다. 시각은 참고용이라 받아들인다.
 *
 * [비밀번호 비교는 PasswordVerifier가 한다] (6-5c)
 * "없는 아이디도 가짜 해시로 비교(시간 차이 공격 방지)"와 "72바이트 초과는 비교 안 함"은
 * 관리자 로그인(AdminAuthService)도 똑같이 지켜야 해서 한 곳으로 꺼냈다. 자세한 이유는 PasswordVerifier 주석.
 * 그래서 이 클래스는 가짜 해시를 만들 필요가 없어졌고, 생성자도 @RequiredArgsConstructor로 돌아왔다.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final MemberMapper memberMapper;
    private final PasswordVerifier passwordVerifier;
    private final RefreshTokenService refreshTokenService;
    private final JwtProvider jwtProvider;
    private final Clock clock;
    private final LoginAttemptLimiter loginAttemptLimiter;

    /**
     * 아이디·비밀번호 로그인 (api.md 4.1).
     *
     * 순서가 중요하다.
     *   1. 잠금 확인        → 잠겼으면 TOO_MANY_LOGIN_ATTEMPTS (DB·BCrypt 전에. 잠긴 사람 요청에 0.1초를 쓰지 않음)
     *   2. 비밀번호 비교    → 틀리면 실패 +1, INVALID_CREDENTIALS (없는 아이디도 같은 응답, 같은 시간: PasswordVerifier)
     *   3. 실패 기록 지움   → 비밀번호를 맞혔으니 (탈퇴 회원이어도 본인이 맞힌 것)
     *   4. 탈퇴 확인        → MEMBER_WITHDRAWN
     *
     * 탈퇴 확인(4)을 비밀번호 비교(2)보다 먼저 하면, 비밀번호를 모르는 사람에게도
     * "이 아이디는 있었는데 탈퇴했다"가 드러난다. 비밀번호를 맞힌 사람(= 본인)에게만 탈퇴 사실을 알려준다.
     *
     * @param clientIp 요청한 사람의 IP. 컨트롤러가 request.getRemoteAddr()로 넘긴다 (server.forward-headers-strategy)
     */
    public IssuedTokens login(LoginRequest request, String clientIp) {
        loginAttemptLimiter.checkNotLocked(request.loginId(), clientIp);

        Optional<Member> found = memberMapper.findByLoginId(request.loginId());

        // 아이디가 없으면 null을 넘긴다. PasswordVerifier가 null이면 가짜 해시로 똑같이 비교해서 시간을 맞춘다.
        String storedHash = found.map(Member::getPasswordHash).orElse(null);

        if (!passwordVerifier.matches(request.password(), storedHash)) {
            // 없는 아이디도 실패로 센다. 세지 않으면 "없는 아이디는 잠기지 않는다"로 아이디 유무가 드러난다.
            loginAttemptLimiter.recordFailure(request.loginId(), clientIp);
            throw invalidCredentials();
        }

        loginAttemptLimiter.recordSuccess(request.loginId(), clientIp);

        // matches가 true면 storedHash가 있었다는 뜻이라 found는 반드시 있다.
        // orElseThrow(): 만약 없다면(있을 수 없는 일) 조용히 넘어가지 않고 바로 터지게 한다.
        Member member = found.orElseThrow();
        if (!member.isActive()) {
            throw new BusinessException(ErrorCode.MEMBER_WITHDRAWN, "memberId=" + member.getMemberId());
        }

        memberMapper.updateLastLoginAt(member.getMemberId(), LocalDateTime.now(clock));
        return issueTokens(member, refreshTokenService.issue(member.getMemberId()));
    }

    /**
     * Access Token 재발급 (api.md 4.2). Refresh Token도 새로 바뀐다 (6-4 rotate).
     *
     * 교체한 다음 회원 상태를 본다. 탈퇴한 회원이면 방금 만든 새 토큰을 포함해 묶음 전체를 끊는다.
     * (6-4 검토: 확인하지 않으면 탈퇴한 회원이 30분마다 재발급받아 계속 로그인 상태로 남는다)
     */
    public IssuedTokens refresh(String rawRefreshToken) {
        // 쿠키가 없으면 컨트롤러가 null을 넘긴다 (@CookieValue required = false)
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID);
        }

        RotatedRefreshToken rotated = refreshTokenService.rotate(rawRefreshToken);

        // 토큰은 있는데 회원이 없는 경우는 외래 키 때문에 생길 수 없다. 생겼다면 데이터 오류라 다시 로그인시킨다.
        Member member = memberMapper.findById(rotated.memberId())
                .orElseThrow(() -> new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID,
                        "memberId=" + rotated.memberId()));

        if (!member.isActive()) {
            refreshTokenService.logout(rotated.refreshToken());   // 같은 묶음 전체 무효화
            throw new BusinessException(ErrorCode.MEMBER_WITHDRAWN, "memberId=" + member.getMemberId());
        }

        return issueTokens(member, rotated.refreshToken());
    }

    /**
     * 로그아웃 (api.md 3.1, FR-AUTH-03). 쿠키가 없어도 오류를 내지 않는다.
     * 쿠키가 없으면 무효화할 토큰이 없을 뿐, "로그아웃 상태"라는 목적은 이미 이뤄져 있다.
     */
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            refreshTokenService.logout(rawRefreshToken);
        }
    }

    /** 로그인·재발급 공통: Access Token을 만들고, 응답 본문과 Refresh Token 원문을 묶는다 */
    private IssuedTokens issueTokens(Member member, String rawRefreshToken) {
        String accessToken = jwtProvider.createAccessToken(new AuthUser(member.getMemberId(), UserType.MEMBER));
        TokenResponse body = new TokenResponse(
                accessToken,
                jwtProvider.accessTokenTtl().toSeconds(),
                new TokenResponse.MemberSummary(member.getMemberId(), member.getNickname()));
        return new IssuedTokens(body, rawRefreshToken);
    }

    /** 아이디가 없든 비밀번호가 틀리든 같은 예외. detail도 넣지 않는다 (어느 쪽인지 로그에서도 구분되지 않게). */
    private static BusinessException invalidCredentials() {
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS);
    }
}