/**
 * 회원가입 입력 규칙 (api.md 4.1-1). 서버 규칙과 **똑같이** 맞춘다 (백엔드 @LoginId, SignupRequest.PASSWORD_PATTERN).
 *
 * [화면에서도 검사하는 이유] 서버에 보내기 전에 바로 알려주려고. 진짜 검사는 서버가 한다.
 * 서버 규칙이 바뀌면 여기와 테스트(signupRules.test.ts)도 같이 바꾼다.
 *
 * 함수는 틀렸으면 화면에 보여줄 문장, 맞으면 null을 돌려준다.
 */

/** 아이디: 영문 소문자·숫자 4~20자 */
export const LOGIN_ID_PATTERN = /^[a-z0-9]{4,20}$/

/**
 * 비밀번호: 8~64자, 영문·숫자·특수문자를 모두 포함, 키보드의 영문 자판 글자(ASCII)만, 공백 불가.
 * 서버 정규식을 그대로 옮겼다. 특수문자는 ASCII 표의 네 구간 (!"#$%&'()*+,-./  :;<=>?@  [\]^_`  {|}~)
 */
export const PASSWORD_PATTERN = /^(?=.*[A-Za-z])(?=.*[0-9])(?=.*[!-/:-@[-`{-~])[!-~]{8,64}$/

export const NICKNAME_MIN = 2
export const NICKNAME_MAX = 20

export const PASSWORD_GUIDE = '영문·숫자·특수문자를 모두 넣어 8~64자 (한글·공백은 쓸 수 없음)'

export function checkLoginId(value: string): string | null {
  if (value === '') {
    return '아이디를 입력해 주세요'
  }
  if (!LOGIN_ID_PATTERN.test(value)) {
    return '영문 소문자와 숫자로 4~20자여야 합니다'
  }
  return null
}

export function checkPassword(value: string): string | null {
  if (value === '') {
    return '비밀번호를 입력해 주세요'
  }
  if (!PASSWORD_PATTERN.test(value)) {
    return PASSWORD_GUIDE
  }
  return null
}

/** 비밀번호 확인 칸. 서버에는 보내지 않고 화면에서만 검사한다 (잘못 친 비밀번호로 가입하지 않게) */
export function checkPasswordConfirm(password: string, confirm: string): string | null {
  if (confirm === '') {
    return '비밀번호를 한 번 더 입력해 주세요'
  }
  if (password !== confirm) {
    return '비밀번호가 서로 다릅니다'
  }
  return null
}

/** 닉네임: 앞뒤 공백을 지우고 2~20자 (서버도 strip 뒤에 검사) */
export function checkNickname(value: string): string | null {
  const trimmed = value.trim()
  if (trimmed === '') {
    return '닉네임을 입력해 주세요'
  }
  if (trimmed.length < NICKNAME_MIN || trimmed.length > NICKNAME_MAX) {
    return `${NICKNAME_MIN}~${NICKNAME_MAX}자여야 합니다`
  }
  return null
}