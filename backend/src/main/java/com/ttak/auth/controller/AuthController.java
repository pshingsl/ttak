package com.ttak.auth.controller;

import com.ttak.auth.dto.LoginIdExistsResponse;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.dto.SignupResponse;
import com.ttak.auth.service.SignupService;
import com.ttak.auth.validation.LoginId;
import com.ttak.common.response.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 인증 API (api.md 3.1). 이번 묶음은 회원가입과 아이디 중복 확인. 로그인·재발급·로그아웃은 6-4, 6-5에서 추가한다.
 *
 * 두 API 모두 로그인 없이 부를 수 있다. 공개 목록은 SecurityConfig에 이미 있다 (PUBLIC_POST, PUBLIC_GET).
 *
 * 컨트롤러는 요청을 받고 응답을 감싸는 일만 한다. 규칙(중복 확인, 해시)은 SignupService에 있다.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final SignupService signupService;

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
}