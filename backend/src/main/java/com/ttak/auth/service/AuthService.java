package com.ttak.auth.service;

import com.ttak.auth.dto.LoginRequest;
import com.ttak.auth.dto.TokenResponse;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.member.domain.Member;
import com.ttak.member.mapper.MemberMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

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
 */
@Service
public class AuthService {

    /** BCrypt는 비밀번호의 앞 72바이트만 쓴다 (PasswordConfig 주석). */
    private static final int BCRYPT_MAX_BYTES = 72;

    private final MemberMapper memberMapper;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final JwtProvider jwtProvider;
    private final Clock clock;
    private final LoginAttemptLimiter loginAttemptLimiter;

    /**
     * 없는 아이디로 로그인할 때 비교에 쓰는 가짜 해시. 서버가 켜질 때 한 번 만든다.
     *
     * [왜 필요한가: 시간 차이 공격]
     * 없는 아이디면 바로 401, 있는 아이디면 BCrypt 비교(0.1초) 후 401이라면,
     * 응답 시간만 재도 "이 아이디는 있다"를 알 수 있다. 응답 메시지를 똑같이 맞춘 의미가 사라진다.
     * 그래서 없는 아이디도 이 가짜 해시로 똑같이 BCrypt 비교를 해서 걸리는 시간을 맞춘다.
     * 무작위 값으로 만들어서, 어떤 비밀번호를 넣어도 맞지 않는다.
     */
    private final String dummyHash;

    // 가짜 해시를 만드는 코드가 있어서 @RequiredArgsConstructor 대신 생성자를 직접 쓴다.
    public AuthService(MemberMapper memberMapper, PasswordEncoder passwordEncoder,
                       RefreshTokenService refreshTokenService, JwtProvider jwtProvider, Clock clock,
                       LoginAttemptLimiter loginAttemptLimiter) {
        this.memberMapper = memberMapper;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.jwtProvider = jwtProvider;
        this.clock = clock;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.dummyHash = passwordEncoder.encode("dummy-" + UUID.randomUUID());
    }

    /**
     * 아이디·비밀번호 로그인 (api.md 4.1).
     *
     * 순서가 중요하다.
     *   1. 비밀번호 비교 → 틀리면 INVALID_CREDENTIALS (없는 아이디와 같은 응답, 같은 시간)
     *   2. 탈퇴 확인     → MEMBER_WITHDRAWN
     * 탈퇴 확인을 먼저 하면, 비밀번호를 모르는 사람에게도 "이 아이디는 있었는데 탈퇴했다"가 드러난다.
     * 비밀번호를 맞힌 사람(= 본인)에게만 탈퇴 사실을 알려준다.
     */
    public IssuedTokens login(LoginRequest request, String clientIp) {
        loginAttemptLimiter.checkNotLocked(request.loginId(), clientIp);

        // 72바이트를 넘으면 BCrypt가 비교하지 못하거나(버전에 따라 예외) 뒤를 무시한다.
        // 가입 규칙상 그런 비밀번호는 있을 수 없으니, 비교하지 않고 바로 실패로 답한다.
        if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw invalidCredentials();
        }

        Optional<Member> found = memberMapper.findByLoginId(request.loginId());

        // 아이디가 없어도 가짜 해시로 비교한다 (위 dummyHash 주석). 비교를 "건너뛰지" 않는 게 핵심이다.
        String hashToCompare = found.map(Member::getPasswordHash).orElse(dummyHash);
        boolean passwordMatches = passwordEncoder.matches(request.password(), hashToCompare);

        if (found.isEmpty() || !passwordMatches) {
            loginAttemptLimiter.recordFailure(request.loginId(), clientIp);
            throw invalidCredentials();
        }

        loginAttemptLimiter.recordSuccess(request.loginId(), clientIp);

        Member member = found.get();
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