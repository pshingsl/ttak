import { describe, expect, it } from 'vitest'
import { safeReturnTo } from '../../utils/format'
import { loginUrlForAddToCart, parseAddToCart } from './cartQuantity'

describe('parseAddToCart (주소의 담으려던 수량)', () => {
  it('1~99 정수만 받는다', () => {
    expect(parseAddToCart(new URLSearchParams('addToCart=2'))).toBe(2)
    expect(parseAddToCart(new URLSearchParams('addToCart=0'))).toBeNull()
    expect(parseAddToCart(new URLSearchParams('addToCart=100'))).toBeNull()
    expect(parseAddToCart(new URLSearchParams('addToCart=abc'))).toBeNull()
    expect(parseAddToCart(new URLSearchParams(''))).toBeNull()
  })
})

describe('loginUrlForAddToCart', () => {
  it('로그인 뒤 돌아올 주소(returnTo)에 상품과 수량이 들어간다', () => {
    const url = new URL(loginUrlForAddToCart(105, 3), 'http://localhost')
    const returnTo = url.searchParams.get('returnTo')

    expect(url.pathname).toBe('/login')
    expect(returnTo).toBe('/products/105?addToCart=3')
    // 로그인 화면의 열린 리다이렉트 검사(safeReturnTo)를 통과하는 우리 사이트 경로여야 한다
    expect(safeReturnTo(returnTo, '/')).toBe('/products/105?addToCart=3')
  })
})