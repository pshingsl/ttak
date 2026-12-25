import { describe, expect, it } from 'vitest'
import { formatPeriod, formatRate, periodOf, statusOf, toApiRange } from './settlementRules'

/** 판매자 정산 화면 규칙 (api.md 4.13, F-2-4 결정). 날짜는 고정 값으로 확인한다 */

const TODAY = '2026-12-25'

describe('periodOf (주소창 → 기간)', () => {
  it('아무것도 없으면 전체', () => {
    expect(periodOf(new URLSearchParams())).toEqual({ kind: 'quick', range: 'all' })
  })

  it('빠른 선택', () => {
    expect(periodOf(new URLSearchParams('range=3m'))).toEqual({ kind: 'quick', range: '3m' })
    expect(periodOf(new URLSearchParams('range=2y'))).toEqual({ kind: 'quick', range: 'all' })
  })

  it('직접 날짜가 맞으면 빠른 선택보다 먼저. 앞뒤가 바뀌었거나 날짜가 아니면 무시', () => {
    expect(periodOf(new URLSearchParams('from=2026-11-01&to=2026-11-30&range=1m'))).toEqual({
      kind: 'custom',
      from: '2026-11-01',
      to: '2026-11-30',
    })
    expect(periodOf(new URLSearchParams('from=2026-12-01&to=2026-11-01'))).toEqual({ kind: 'quick', range: 'all' })
    expect(periodOf(new URLSearchParams('from=2026-11-01&to=nope'))).toEqual({ kind: 'quick', range: 'all' })
    expect(periodOf(new URLSearchParams('from=2026-11-01'))).toEqual({ kind: 'quick', range: 'all' }) // 한쪽만은 서버도 400
  })
})

describe('toApiRange (보낼 때는 [from, to), to 미포함)', () => {
  it('전체면 둘 다 null', () => {
    expect(toApiRange({ kind: 'quick', range: 'all' }, TODAY)).toEqual({ from: null, to: null })
  })

  it('최근 N개월: N개월 전 ~ 오늘 포함(to = 내일)', () => {
    expect(toApiRange({ kind: 'quick', range: '1m' }, TODAY)).toEqual({ from: '2026-11-25', to: '2026-12-26' })
    expect(toApiRange({ kind: 'quick', range: '6m' }, TODAY)).toEqual({ from: '2026-06-25', to: '2026-12-26' })
  })

  it('직접 날짜: 화면의 끝 날짜(포함)에 하루를 더해 보낸다. 달·해가 넘어가도', () => {
    expect(toApiRange({ kind: 'custom', from: '2026-11-01', to: '2026-11-30' }, TODAY)).toEqual({ from: '2026-11-01', to: '2026-12-01' })
    expect(toApiRange({ kind: 'custom', from: '2026-12-01', to: '2026-12-31' }, TODAY)).toEqual({ from: '2026-12-01', to: '2027-01-01' })
  })
})

describe('statusOf', () => {
  it('아는 상태만, 아니면 전체(null)', () => {
    expect(statusOf(new URLSearchParams('status=PAID'))).toBe('PAID')
    expect(statusOf(new URLSearchParams('status=paid'))).toBeNull()
    expect(statusOf(new URLSearchParams())).toBeNull()
  })
})

describe('표시', () => {
  it('정산 기간은 끝이 미포함이라 하루 전 날짜까지', () => {
    expect(formatPeriod('2026-11-16T00:00:00', '2026-11-23T00:00:00')).toBe('2026-11-16 ~ 2026-11-22')
    expect(formatPeriod('2026-12-28T00:00:00', '2027-01-04T00:00:00')).toBe('2026-12-28 ~ 2027-01-03')
  })

  it('요율은 1% = 100', () => {
    expect(formatRate(1200)).toBe('12%')
    expect(formatRate(1250)).toBe('12.5%')
    expect(formatRate(5)).toBe('0.05%')
    expect(formatRate(null)).toBe('-')
  })
})