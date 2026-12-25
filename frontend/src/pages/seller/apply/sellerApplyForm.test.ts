import { describe, expect, it } from 'vitest'
import {
  bankName,
  checkApply,
  EMPTY_APPLY,
  fieldOfServer,
  formatAccountNumber,
  formatBusinessNumber,
  toApplicationInput,
  type ApplyValues,
} from './sellerApplyForm'

/** 판매자 신청 입력 규칙 (api.md 4.3). 값은 모두 가짜 (conventions.md 16장) */
const VALID: ApplyValues = {
  businessNumber: '000-00-00000',
  businessName: '테스트공방',
  bankCode: '004',
  accountNumber: '0000000000123',
  accountHolder: '홍길동',
}

describe('formatBusinessNumber (사업자번호 자동 하이픈)', () => {
  it.each([
    ['123', '123'],
    ['1234', '123-4'],
    ['12345', '123-45'],
    ['123456', '123-45-6'],
    ['1234567890', '123-45-67890'],
  ])('%s → %s', (input, expected) => {
    expect(formatBusinessNumber(input)).toBe(expected)
  })

  it('글자·공백은 버리고 10자리에서 멈춘다', () => {
    expect(formatBusinessNumber('12a3 45-678901234')).toBe('123-45-67890')
  })
})

describe('formatAccountNumber (계좌번호는 숫자만, 하이픈 없음)', () => {
  it('하이픈·글자를 버리고 16자리에서 멈춘다', () => {
    expect(formatAccountNumber('000-0000-0000-00')).toBe('0000000000000')
    expect(formatAccountNumber('12345678901234567890')).toBe('1234567890123456')
  })
})

describe('checkApply (서버 SellerApplicationRequest와 같은 규칙)', () => {
  it('맞는 값이면 오류 없음', () => {
    expect(checkApply(VALID)).toEqual({})
  })

  it('빈 양식이면 다섯 칸 모두 오류', () => {
    expect(Object.keys(checkApply(EMPTY_APPLY)).sort()).toEqual(
      ['accountHolder', 'accountNumber', 'bankCode', 'businessName', 'businessNumber'].sort(),
    )
  })

  it('사업자번호는 숫자 10자리', () => {
    expect(checkApply({ ...VALID, businessNumber: '000-00-0000' }).businessNumber).toBeDefined()
  })

  it('계좌번호는 숫자 10~16자리', () => {
    expect(checkApply({ ...VALID, accountNumber: '123456789' }).accountNumber).toBeDefined()
    expect(checkApply({ ...VALID, accountNumber: '1234567890' }).accountNumber).toBeUndefined()
    expect(checkApply({ ...VALID, accountNumber: '1234567890123456' }).accountNumber).toBeUndefined()
  })

  it('상호 100자, 예금주 50자까지. 공백만은 빈 값', () => {
    expect(checkApply({ ...VALID, businessName: '가'.repeat(100) }).businessName).toBeUndefined()
    expect(checkApply({ ...VALID, businessName: '가'.repeat(101) }).businessName).toBeDefined()
    expect(checkApply({ ...VALID, accountHolder: '가'.repeat(51) }).accountHolder).toBeDefined()
    expect(checkApply({ ...VALID, accountHolder: '   ' }).accountHolder).toBeDefined()
  })
})

describe('toApplicationInput', () => {
  it('숫자만 남기고 앞뒤 공백을 지운다', () => {
    expect(toApplicationInput({ ...VALID, businessName: '  테스트공방 ', accountHolder: ' 홍길동 ' })).toEqual({
      businessNumber: '0000000000',
      businessName: '테스트공방',
      account: { bankCode: '004', accountNumber: '0000000000123', accountHolder: '홍길동' },
    })
  })
})

describe('fieldOfServer (api.md 4.3 오류 칸 이름)', () => {
  it('account.으로 시작하는 칸을 화면 칸으로 바꾼다', () => {
    expect(fieldOfServer('account.accountNumber')).toBe('accountNumber')
    expect(fieldOfServer('account.bankCode')).toBe('bankCode')
    expect(fieldOfServer('businessNumber')).toBe('businessNumber')
    expect(fieldOfServer('unknown')).toBeNull()
  })
})

describe('bankName', () => {
  it('목록에 있으면 이름, 없으면 코드', () => {
    expect(bankName('004')).toBe('KB국민은행')
    expect(bankName('999')).toBe('은행 코드 999')
  })
})