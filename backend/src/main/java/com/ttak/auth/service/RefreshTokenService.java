package com.ttak.auth.service;

import com.ttak.auth.domain.RefreshToken;
import com.ttak.auth.mapper.RefreshTokenMapper;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Refresh Token 발급, 교체(재발급), 재사용 탐지, 무효화 (FR-AUTH-02, 03, NFR-SEC-02, S-06).
 *
 * 이 서비스는 "토큰 원문"을 다루는 유일한 곳이다.
 * 원문은 발급할 때 만들어 돌려주고(→ 6-5에서 쿠키로 보냄), 저장은 항상 해시로 한다.
 * 원문을 로그에 남기지 않는다 (conventions.md 10장).
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);

    /**
     * 암호학적으로 안전한 난수 생성기. 예측할 수 없는 값을 만든다.
     * java.util.Random은 앞의 값 몇 개로 다음 값을 맞힐 수 있어서 토큰에 쓰면 안 된다.
     * 여러 스레드가 함께 써도 안전해서 하나만 만들어 둔다.
     */
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** 토큰 원문 길이. 32바이트 = 256비트. 하나씩 맞혀 보는 공격으로는 사실상 맞힐 수 없는 크기다. */
    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenMapper refreshTokenMapper;
    private final RefreshTokenProperties properties;
    private final Clock clock;

    /**
     * 로그인할 때 새 로그인 묶음으로 토큰을 발급한다.
     * @return 토큰 원문. 쿠키로 보낸 뒤에는 서버 어디에도 남지 않는다.
     */
    @Transactional
    public String issue(long memberId) {
        // UUID.randomUUID(): 무작위 UUID. 로그인할 때마다 새 묶음이 생긴다.
        // 다른 기기의 로그인은 묶음이 달라서, 한 기기의 도난 탐지가 다른 기기에 영향을 주지 않는다.
        return issueInFamily(memberId, UUID.randomUUID().toString(), now());
    }

    /**
     * 토큰을 교체한다(재발급). 받은 토큰은 "교체됨"이 되고, 같은 묶음의 새 토큰을 돌려준다.
     *
     * 판단 순서 (api.md 4.2 재사용 탐지 표):
     *   1. 없는 토큰                         → 401
     *   2. 무효화됐거나 만료됨                → 401
     *   3. 이미 교체됨 + 10초 이내            → 401만 (여러 탭이 동시에 재발급한 정상 상황)
     *   4. 이미 교체됨 + 10초 넘음            → 같은 묶음 전부 무효화 + WARN 로그 + 401 (도난)
     *   5. 정상                              → 교체 + 새 토큰
     *
     * [noRollbackFor = BusinessException.class를 붙인 이유] ★ 중요
     * @Transactional은 기본적으로 RuntimeException이 나면 이 메서드에서 한 DB 변경을 모두 되돌린다(롤백).
     * 4번은 "묶음 무효화(UPDATE)"를 한 다음 401(BusinessException)을 던진다.
     * 그대로 두면 예외 때문에 무효화가 롤백되어, 도난을 탐지해 놓고 아무것도 막지 못한다.
     * 그래서 BusinessException일 때는 롤백하지 않게 한다. DB 오류 같은 다른 예외는 여전히 롤백된다.
     *
     * [알고 받아들이는 점] 서버가 교체한 뒤 응답(새 쿠키)이 네트워크에서 사라지면, 클라이언트는 옛 토큰을 계속 갖고 있다.
     * 10초가 지나 그 토큰으로 다시 오면 도난으로 판단해 로그아웃된다. 드물게 다시 로그인하는 대가로 받아들인다.
     * 모바일 앱처럼 연결이 자주 끊기는 환경이면 reuse-grace를 늘리는 걸 검토한다
     */
    @Transactional(noRollbackFor = BusinessException.class)
    public RotatedRefreshToken rotate(String rawToken) {
        LocalDateTime now = now();

        RefreshToken token = refreshTokenMapper.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> invalid(null));

        if (token.isRevoked() || token.isExpired(now)) {
            throw invalid(token);
        }

        if (token.isReplaced()) {
            if (token.isReplacedWithin(now, properties.reuseGrace())) {
                throw invalid(token);
            }
            refreshTokenMapper.revokeFamily(token.getFamilyId(), now);
            // 도난이 의심되는 상황이라 배포 서버에서도 보이게 WARN으로 남긴다.
            // 회원 ID와 묶음 ID만 남기고 토큰 값은 남기지 않는다 (api.md 4.2).
            log.warn("Refresh Token 재사용 탐지, 로그인 묶음 무효화: memberId={}, familyId={}",
                    token.getMemberId(), token.getFamilyId());
            throw invalid(token);
        }

        // 조건부 UPDATE: 같은 토큰으로 동시에 온 다른 요청이 먼저 교체했으면 0이 나온다 → 3번과 같은 상황
        if (refreshTokenMapper.markReplaced(token.getRefreshTokenId(), now) == 0) {
            throw invalid(token);
        }

        String newRawToken = issueInFamily(token.getMemberId(), token.getFamilyId(), now);
        return new RotatedRefreshToken(token.getMemberId(), newRawToken);
    }

    /**
     * 로그아웃 (FR-AUTH-03). 받은 토큰의 로그인 묶음을 모두 무효화한다.
     * 한 토큰만이 아니라 묶음 전체를 끊는 이유: 같은 로그인에서 10초 안에 재발급된 토큰이 있을 수 있다.
     *
     * 없는 토큰이나 이미 무효인 토큰이어도 오류를 내지 않는다.
     * 로그아웃의 목적은 "이 토큰을 못 쓰게 하는 것"이고, 이미 못 쓰는 상태면 목적을 이룬 것이다.
     */
    @Transactional
    public void logout(String rawToken) {
        refreshTokenMapper.findByTokenHash(hash(rawToken))
                .ifPresent(token -> refreshTokenMapper.revokeFamily(token.getFamilyId(), now()));
    }

    private String issueInFamily(long memberId, String familyId, LocalDateTime now) {
        String rawToken = generateRawToken();
        refreshTokenMapper.insert(RefreshToken.issue(memberId, hash(rawToken), familyId, now, properties.ttl()));
        return rawToken;
    }

    /**
     * 무작위 32바이트를 URL에 안전한 Base64 글자 43자로 바꾼다.
     * (쿠키 값에 +, /, = 같은 글자가 있으면 따로 처리해야 해서 URL 안전한 Base64를 쓴다)
     * 관리자 토큰(AdminRefreshTokenService)도 같은 방식으로 만들어서 패키지 안에 열어 뒀다 (private 아님).
     */
    static String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * 토큰 원문 → SHA-256 해시 → 16진수 64자. DB에는 이 값만 저장한다.
     *
     * 비밀번호처럼 느린 BCrypt를 쓰지 않는 이유: 비밀번호는 사람이 만들어서 짧고 예측 가능하지만,
     * 이 토큰은 256비트 무작위 값이라 빠른 해시로도 맞힐 수 없다. 그리고 요청마다 해시해야 해서 빨라야 한다.
     *
     * 테스트에서 DB 값과 비교하려고 패키지 안에서 쓸 수 있게 열어 뒀다 (private 아님).
     */
    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);   // Java 17부터 있는 16진수 변환 도구
        } catch (NoSuchAlgorithmException e) {
            // 모든 자바 실행 환경은 SHA-256을 반드시 지원한다 (자바 표준 규칙). 여기 올 일은 없다.
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    /** detail에는 ID만 넣는다 (conventions.md 8장). 토큰을 못 찾은 경우는 ID도 없다. */
    private static BusinessException invalid(RefreshToken token) {
        return token == null
                ? new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID)
                : new BusinessException(ErrorCode.REFRESH_TOKEN_INVALID, "refreshTokenId=" + token.getRefreshTokenId());
    }
}