package com.ttak.auth.dto;

import com.ttak.auth.validation.LoginId;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 회원가입 요청 (api.md 4.1-1, FR-AUTH-06).
 *
 * [검증 어노테이션 기초]
 * 컨트롤러에서 @Valid를 붙이면, Spring이 JSON을 이 객체로 바꾼 직후 아래 어노테이션 규칙을 검사한다.
 * 하나라도 어기면 컨트롤러 메서드는 실행되지 않고 MethodArgumentNotValidException이 난다.
 * → GlobalExceptionHandler가 400 INVALID_INPUT + fields(어떤 필드가 왜 틀렸는지)로 바꾼다.
 *
 * message에는 "규칙"만 쓰고 사용자가 보낸 값은 넣지 않는다 (conventions.md 10장 L-5).
 * 특히 비밀번호가 오류 응답이나 로그에 나가면 안 된다.
 *
 * @NotNull + @Pattern을 쓴 이유: @Pattern은 null을 "통과"로 본다(값이 없으면 검사할 게 없다는 뜻).
 * 그래서 null은 @NotNull이 막고, 빈 문자열 ""은 @Pattern이 막는다. @NotBlank까지 붙이면 ""일 때 오류가 두 개 나온다.
 */
public record SignupRequest (

        @NotNull(message = "필수 값 입니다.")
        @LoginId
        String loginId,

        @NotNull(message = "필수 값 입니다.")
        @Pattern(regexp = PASSWORD_PATTERN, message = "영문, 숫자, 특수문자를 모두 포함해 8~64자여야 합니다")
        String password,

        @NotBlank(message = "필수 값 입니다.")
        @Size(min = 2, max = 20, message = "2~20자여야 합니다")
        String nickname
) {

    /**
     * 비밀번호 규칙: 8~64자, 영문·숫자·특수문자를 모두 포함, 키보드의 영문 자판 글자(ASCII)만 (api.md 4.1-1).
     *
     *   (?=.*[A-Za-z])      어딘가에 영문이 한 글자 이상 있어야 함 ("앞을 살펴보기"라는 정규식 문법. 위치를 옮기지 않고 확인만 함)
     *   (?=.*[0-9])         어딘가에 숫자가 한 글자 이상
     *   (?=.*[!-/:-@\[-`{-~])  어딘가에 특수문자가 한 글자 이상. ASCII 표에서 특수문자가 모여 있는 네 구간이다
     *                         (!"#$%&'()*+,-./  :;<=>?@  [\]^_`  {|}~)
     *   [!-~]{8,64}         전체는 ASCII 표의 '!'부터 '~'까지(공백 제외 키보드 글자)로 8~64자
     *
     * 한글을 막는 이유: BCrypt는 비밀번호의 앞 72바이트만 쓴다 (PasswordConfig 주석).
     *   한글은 한 글자가 3바이트라, 한글 30자 비밀번호는 90바이트 → 뒤의 18바이트는 무시된다.
     *   그러면 앞 24글자만 맞으면 로그인되는 비밀번호가 된다. ASCII만 받으면 64자 = 64바이트라 72바이트 안에 들어온다.
     */
    public static final String PASSWORD_PATTERN = "^(?=.*[A-Za-z])(?=.*[0-9])(?=.*[!-/:-@\\[-`{-~])[!-~]{8,64}$";

    /**
     * 간결한 생성자. JSON을 이 객체로 바꾸는 순간, 검증(@Valid)보다 먼저 실행된다.
     *
     * 닉네임 앞뒤 공백은 사용자가 모르고 넣는 경우가 많아서, 막지 않고 지운다.
     * 검증은 지운 값으로 하므로, "  가  "는 지우면 "가" 1자라 @Size(min = 2)에 걸린다.
     *
     * strip(): Java 11에 생긴 메서드. 옛날 trim()은 영문 공백만 지우지만, strip()은 전각 공백(　) 같은
     * 유니코드 공백도 지운다. 한글 입력기에서 전각 공백이 섞여 들어오는 경우가 있어서 strip()을 쓴다.
     *
     * record의 간결한 생성자에서는 파라미터(nickname)에 새 값을 넣을 수 있고, 그 값이 그대로 필드에 들어간다.
     *
     * 아이디와 비밀번호는 지우지 않는다.
     * - 아이디: 공백이 들어가면 @LoginId가 막는다. 몰래 고쳐서 받으면 사용자가 자기 아이디를 다르게 기억한다.
     * - 비밀번호: 사용자가 친 그대로여야 로그인할 때 똑같이 맞출 수 있다.
     */
    public SignupRequest {
        nickname = (nickname == null) ? null : nickname.strip();
    }

    /**
     * record는 toString()을 자동으로 만드는데, 그대로 두면 "SignupRequest[loginId=..., password=Test1234!, ...]"처럼
     * 비밀번호 원문이 들어간다. 누가 log.info("요청: {}", request)를 쓰는 순간 로그에 비밀번호가 남는다 (NFR-SEC-08).
     * 그래서 비밀번호를 가린 toString()으로 바꿔 둔다.
     */
    @Override
    public String toString() {
        return "SignupRequest[loginId=" + loginId + ", password=***, nickname=" + nickname + "]";
    }
}