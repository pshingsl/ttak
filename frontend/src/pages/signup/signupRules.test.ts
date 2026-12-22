import { describe, expect, it } from 'vitest'
import { checkLoginId, checkNickname, checkPassword, checkPasswordConfirm } from './signupRules'

/** 서버 규칙(api.md 4.1-1, 백엔드 SignupRequest)과 같은지 확인한다. 서버 쪽 테스트와 같은 예시를 쓴다 */
describe('아이디 (영문 소문자·숫자 4~20자)', () => {
  it.each(['demo', 'testuser01', 'a'.repeat(20)])('통과: %s', (value) => {
    expect(checkLoginId(value)).toBeNull()
  })

  it.each(['abc', 'a'.repeat(21), 'Demo', 'test_user', 'test user', '테스트', ''])('거절: "%s"', (value) => {
    expect(checkLoginId(value)).not.toBeNull()
  })
})

describe('비밀번호 (8~64자, 영문·숫자·특수문자 모두, ASCII만, 공백 불가)', () => {
  it.each(['Test1234!', 'abcd123~', 'a1' + '!'.repeat(62)])('통과: %s', (value) => {
    expect(checkPassword(value)).toBeNull()
  })

  it.each([
    ['7자', 'Tes123!'],
    ['65자', 'a1' + '!'.repeat(63)],
    ['특수문자 없음', 'Test12345'],
    ['숫자 없음', 'Testtest!'],
    ['영문 없음', '1234567!'],
    ['공백', 'Test 1234!'],
    ['한글', '테스트1234!a'],
  ])('거절: %s', (_reason, value) => {
    expect(checkPassword(value)).not.toBeNull()
  })
})

describe('비밀번호 확인', () => {
  it('같으면 통과, 다르면 거절', () => {
    expect(checkPasswordConfirm('Test1234!', 'Test1234!')).toBeNull()
    expect(checkPasswordConfirm('Test1234!', 'Test1234@')).toBe('비밀번호가 서로 다릅니다')
  })
})

describe('닉네임 (앞뒤 공백을 지우고 2~20자)', () => {
  it('공백을 지운 길이로 검사한다 (서버도 strip 뒤 검사)', () => {
    expect(checkNickname('  가나  ')).toBeNull()
    expect(checkNickname('  가  ')).not.toBeNull()
    expect(checkNickname('가'.repeat(21))).not.toBeNull()
  })
})