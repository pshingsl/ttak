import { describe, expect, it } from 'vitest'
import { checkTrackingNo, filterOf, formatTrackingNo, statusOfFilter } from './sellerOrderRules'

/** 판매자 주문 관리 규칙 (api.md 4.9, 4.9-1). 값은 모두 가짜 */

describe('filterOf (주소창 → 거르기)', () => {
  it('없거나 모르는 값이면 발송 대기부터 (F-2-3 결정)', () => {
    expect(filterOf(null)).toBe('PAID')
    expect(filterOf('PAYMENT_PENDING')).toBe('PAID') // 판매자에게는 없는 상태 (서버도 400)
    expect(filterOf('nope')).toBe('PAID')
  })

  it('아는 값은 그대로, 전체는 API에 null', () => {
    expect(filterOf('SHIPPED')).toBe('SHIPPED')
    expect(filterOf('ALL')).toBe('ALL')
    expect(statusOfFilter('ALL')).toBeNull()
    expect(statusOfFilter('DELIVERED')).toBe('DELIVERED')
  })
})

describe('송장번호 (백엔드 TRACKING_NO_REGEX와 같은 규칙)', () => {
  it('숫자만 남기고 14자리에서 멈춘다', () => {
    expect(formatTrackingNo('1234-5678-9012')).toBe('123456789012')
    expect(formatTrackingNo('12345678901234567')).toBe('12345678901234')
    expect(formatTrackingNo('abc')).toBe('')
  })

  it.each([
    ['123456789', false],
    ['1234567890', true],
    ['12345678901234', true],
  ])('%s → 통과 %s', (value, valid) => {
    expect(checkTrackingNo(value) === null).toBe(valid)
  })
})