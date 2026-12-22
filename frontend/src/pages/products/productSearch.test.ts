import { describe, expect, it } from 'vitest'
import { normalizeKeyword, parseProductFilter, toProductSearch, toSearchParams } from './productSearch'

describe('parseProductFilter (주소창 → 검색 조건)', () => {
  it('정상 값을 읽는다', () => {
    const filter = parseProductFilter(new URLSearchParams('categoryId=2&keyword=지갑&page=3'))

    expect(filter).toEqual({ categoryId: 2, keyword: '지갑', page: 3 })
  })

  it('조건이 없으면 전체 목록 1페이지', () => {
    expect(parseProductFilter(new URLSearchParams(''))).toEqual({ categoryId: null, keyword: null, page: 1 })
  })

  it('사용자가 주소를 고쳐 넣은 틀린 값은 없는 것으로 본다 (오류 화면 대신 전체 목록)', () => {
    const filter = parseProductFilter(new URLSearchParams('categoryId=abc&page=-1&keyword=%20%20'))

    expect(filter).toEqual({ categoryId: null, keyword: null, page: 1 })
  })

  it('소수·0 페이지도 1페이지로', () => {
    expect(parseProductFilter(new URLSearchParams('page=1.5')).page).toBe(1)
    expect(parseProductFilter(new URLSearchParams('page=0')).page).toBe(1)
  })
})

describe('toSearchParams (검색 조건 → 주소창)', () => {
  it('기본값은 주소에 쓰지 않는다', () => {
    expect(toSearchParams({ categoryId: null, keyword: null, page: 1 }).toString()).toBe('')
  })

  it('조건을 쓰고, 다시 읽으면 같은 조건이 된다', () => {
    const filter = { categoryId: 1, keyword: '50% 할인', page: 2 }

    expect(parseProductFilter(toSearchParams(filter))).toEqual(filter)
  })
})

describe('toProductSearch (API 요청)', () => {
  it('주소의 page(1부터)를 API의 page(0부터)로 바꾼다', () => {
    expect(toProductSearch({ categoryId: null, keyword: null, page: 1 })).toEqual({
      categoryId: null,
      keyword: null,
      page: 0,
      size: 20,
    })
  })
})

describe('normalizeKeyword (api.md 4.6: 공백을 지우고 1~50자)', () => {
  it('앞뒤 공백을 지운다', () => {
    expect(normalizeKeyword('  지갑 ')).toBe('지갑')
  })

  it('비었으면 null (빈 검색어를 보내면 서버가 400)', () => {
    expect(normalizeKeyword('   ')).toBeNull()
    expect(normalizeKeyword(null)).toBeNull()
  })

  it('50자를 넘으면 50자까지', () => {
    expect(normalizeKeyword('가'.repeat(60))).toHaveLength(50)
  })
})