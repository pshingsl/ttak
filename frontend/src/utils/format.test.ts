import { describe, expect, it } from 'vitest'
import { formatDate, formatDateTime, formatShippingFee, formatWon, safeReturnTo } from './format'

describe('format', () => {
  it('금액은 천 단위 쉼표와 원 (계산하지 않고 표시만)', () => {
    expect(formatWon(30000)).toBe('30,000원')
    expect(formatWon(0)).toBe('0원')
    expect(formatWon(-8800)).toBe('-8,800원')
  })

  it('배송비 0원은 무료배송', () => {
    expect(formatShippingFee(0)).toBe('무료배송')
    expect(formatShippingFee(3000)).toBe('배송비 3,000원')
  })

  it('시각은 서버 값(한국 시간) 그대로 분까지, 없으면 -', () => {
    expect(formatDateTime('2026-11-30T14:05:09')).toBe('2026-11-30 14:05')
    expect(formatDateTime(null)).toBe('-')
  })

  it('날짜에 요일을 붙인다 (지급일 수요일 확인용)', () => {
    expect(formatDate('2026-12-16')).toBe('2026-12-16 (수)')
    expect(formatDate(undefined)).toBe('-')
  })
})

describe('safeReturnTo (열린 리다이렉트 막기)', () => {
  it('우리 사이트 경로만 받는다', () => {
    expect(safeReturnTo('/seller/settlements?page=2', '/')).toBe('/seller/settlements?page=2')
  })

  it('다른 사이트 주소·프로토콜 상대 주소·빈 값은 기본 경로로', () => {
    expect(safeReturnTo('https://evil.example', '/')).toBe('/')
    expect(safeReturnTo('//evil.example', '/')).toBe('/')
    expect(safeReturnTo('/\\evil.example', '/')).toBe('/')
    expect(safeReturnTo(null, '/admin')).toBe('/admin')
  })
})