package com.ttak.auth.controller;

import com.ttak.auth.dto.*;
import com.ttak.auth.service.AdminAuthService;
import com.ttak.auth.service.AdminIssuedTokens;
import com.ttak.auth.service.AuthService;
import com.ttak.auth.service.IssuedTokens;
import com.ttak.auth.service.SignupService;
import com.ttak.auth.validation.LoginId;
import com.ttak.common.response.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 인증 API (api.md 3.1): 회원가입, 아이디 중복 확인, 로그인, 재발급, 로그아웃, 관리자 로그인.
 *
 * 모두 로그인 없이 부를 수 있다. 공개 목록은 SecurityConfig에 있다 (PUBLIC_POST, PUBLIC_GET).
 * 로그아웃도 공개다: Access Token이 만료된 뒤에도 쿠키만으로 로그아웃할 수 있게 (api.md 1.1, 6-5a).
 *
 * 컨트롤러는 요청을 받고 응답을 감싸는 일만 한다. 규칙은 SignupService, AuthService, AdminAuthService에 있다.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final SignupService signupService;
    private final AuthService authService;
    private final RefreshTokenCookies refreshTokenCookies;
    private final AdminAuthService adminAuthService;
    private final AdminRefreshTokenCookies adminRefreshTokenCookies;


    /**
     * 회원가입 (api.md 4.1-1). 성공하면 201 Created.
     *
     * @Valid: SignupRequest의 검증 어노테이션을 실행한다. 이게 없으면 규칙이 있어도 아무도 검사하지 않는다.
     * @RequestBody: 요청 본문의 JSON을 SignupRequest로 바꾼다.
     *
     * ResponseEntity를 쓰는 이유: 기본 상태 코드는 200인데, "새로 만들었다"는 201을 보내려면 상태를 직접 정해야 한다.
     */
    @PostMapping("/signup")
    public ResponseEntity<ApiResponse<SignupResponse>> signup(@Valid @RequestBody SignupRequest request) {
        SignupResponse response = signupService.signup(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
    }

    /**
     * 아이디 중복 확인 (api.md 4.1-2).
     *
     * 경로의 아이디에도 가입과 같은 규칙을 건다. 규칙에 안 맞으면 400이다.
     * (규칙에 안 맞는 아이디는 어차피 가입할 수 없으니 "없음"이라고 답하면, 화면이 "사용 가능"이라고 잘못 보여준다)
     * 파라미터에 붙인 @Pattern은 Spring이 메서드를 부르기 전에 검사하고,
     * 실패하면 HandlerMethodValidationException → GlobalExceptionHandler가 400 + fields로 바꾼다.
     *
     * 이 API는 "그 아이디가 있다"는 사실을 알려주므로 아이디 목록을 알아내는 데 쓰일 수 있다.
     * 그래서 IP별 요청 수 제한(1분 20회)을 적용한다 (6-5, S-02).
     */
    @GetMapping("/login-ids/{loginId}/exists")
    public ApiResponse<LoginIdExistsResponse> exists(@PathVariable @LoginId String loginId) {
        return ApiResponse.ok(new LoginIdExistsResponse(signupService.isLoginIdTaken(loginId)));
    }

    /** ★ 아이디·비밀번호 로그인 (api.md 4.1). Access Token은 본문으로, Refresh Token은 쿠키로. */
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<TokenResponse>> login(@Valid @RequestBody LoginRequest request,
                                                            HttpServletRequest httpRequest) {
        return withRefreshCookie(authService.login(request, httpRequest.getRemoteAddr()));
    }

    /**
     * ★ Access Token 재발급 (api.md 4.2). 요청 본문 없이 쿠키만 받는다.
     *
     * @CookieValue: 요청의 쿠키 중 이름이 refresh_token인 값을 꺼낸다.
     * required = false: 쿠키가 없어도 Spring이 400을 내지 않고 null을 넘긴다.
     *   서비스가 null을 보고 401 REFRESH_TOKEN_INVALID로 답한다 (api.md 4.2: "쿠키가 없거나...").
     */
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<TokenResponse>> refresh(
            @CookieValue(name = RefreshTokenCookies.NAME, required = false) String refreshToken) {
        return withRefreshCookie(authService.refresh(refreshToken));
    }

    /** ★ 로그아웃 (api.md 3.1, FR-AUTH-03). 토큰을 무효화하고 브라우저의 쿠키도 지운다. */
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @CookieValue(name = RefreshTokenCookies.NAME, required = false) String refreshToken) {
        authService.logout(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookies.clear().toString())
                .body(ApiResponse.ok());
    }

    /** 로그인·재발급 공통: 본문은 TokenResponse, Set-Cookie 헤더는 새 Refresh Token */
    private ResponseEntity<ApiResponse<TokenResponse>> withRefreshCookie(IssuedTokens tokens) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookies.create(tokens.refreshToken()).toString())
                .body(ApiResponse.ok(tokens.body()));
    }

    /**
     * 관리자 로그인 (api.md 3.1, FR-AUTH-04). 회원 로그인과 요청 형식이 같아서 LoginRequest를 같이 쓴다.
     * Access Token은 본문으로, Refresh Token은 관리자 쿠키(admin_refresh_token)로 (F-0 결정 C).
     */
    @PostMapping("/admin/login")
    public ResponseEntity<ApiResponse<AdminTokenResponse>> adminLogin(@Valid @RequestBody LoginRequest request,
                                                                      HttpServletRequest httpRequest) {
        return withAdminRefreshCookie(adminAuthService.login(request, httpRequest.getRemoteAddr()));
    }

    /**
     * 관리자 Access Token 재발급 (api.md 4.2-2). 요청 본문 없이 관리자 쿠키만 받는다.
     * 회원 쿠키(refresh_token)로는 안 된다: 이름이 달라서 여기서는 null이 되고 401이다.
     */
    @PostMapping("/admin/refresh")
    public ResponseEntity<ApiResponse<AdminTokenResponse>> adminRefresh(
            @CookieValue(name = AdminRefreshTokenCookies.NAME, required = false) String refreshToken) {
        return withAdminRefreshCookie(adminAuthService.refresh(refreshToken));
    }

    /** 관리자 로그아웃 (api.md 3.1). 로그인 묶음을 무효화하고 관리자 쿠키를 지운다. 회원 쿠키는 건드리지 않는다 */
    @PostMapping("/admin/logout")
    public ResponseEntity<ApiResponse<Void>> adminLogout(
            @CookieValue(name = AdminRefreshTokenCookies.NAME, required = false) String refreshToken) {
        adminAuthService.logout(refreshToken);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, adminRefreshTokenCookies.clear().toString())
                .body(ApiResponse.ok());
    }

    /** 관리자 로그인·재발급 공통: 본문은 AdminTokenResponse, Set-Cookie는 새 관리자 Refresh Token (Max-Age = 남은 시간) */
    private ResponseEntity<ApiResponse<AdminTokenResponse>> withAdminRefreshCookie(AdminIssuedTokens tokens) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        adminRefreshTokenCookies.create(tokens.refreshToken(), tokens.refreshTokenMaxAge()).toString())
                .body(ApiResponse.ok(tokens.body()));
    }
}