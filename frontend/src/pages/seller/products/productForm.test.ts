import { describe, expect, it } from 'vitest'
import type { SellerProduct } from '../../../api/sellerProducts.ts'
import {
  checkImageFile,
  checkProduct,
  EMPTY_PRODUCT,
  formatAmountInput,
  parseAmount,
  productFieldOfServer,
  toProductInput,
  valuesOf,
  type ProductValues,
} from './productForm'

/** 상품 등록·수정 입력 규칙 (api.md 4.5). 값은 모두 가짜 (conventions.md 16장) */
const VALID: ProductValues = { name: '테스트 지갑', categoryId: '1', price: '30,000', shippingFee: '3,000' }

describe('formatAmountInput (숫자만 + 자동 쉼표)', () => {
  it.each([
    ['30000', '30,000'],
    ['1000000', '1,000,000'],
    ['100000000', '100,000,000'],
    ['0', '0'],
    ['', ''],
  ])('%s → %s', (input, expected) => {
    expect(formatAmountInput(input)).toBe(expected)
  })

  it('글자는 버리고, 앞의 0은 지우고, 9자리에서 멈춘다', () => {
    expect(formatAmountInput('3만원')).toBe('3')
    expect(formatAmountInput('0030')).toBe('30')
    expect(formatAmountInput('12345678901')).toBe('123,456,789')
  })
})

describe('parseAmount', () => {
  it('쉼표 글자를 숫자로, 비었으면 null', () => {
    expect(parseAmount('30,000')).toBe(30000)
    expect(parseAmount('0')).toBe(0)
    expect(parseAmount('')).toBeNull()
  })
})

describe('checkProduct (백엔드 Product 상수와 같은 범위)', () => {
  it('맞는 값이면 오류 없음', () => {
    expect(checkProduct(VALID)).toEqual({})
  })

  it('빈 양식이면 네 칸 모두 오류. 배송비를 비우면 0원으로 보지 않는다', () => {
    const errors = checkProduct(EMPTY_PRODUCT)
    expect(Object.keys(errors).sort()).toEqual(['categoryId', 'name', 'price', 'shippingFee'])
    expect(errors.shippingFee).toBe('배송비를 입력해 주세요 (무료배송은 0)')
  })

  it.each([
    ['99', true],
    ['100', false],
    ['100,000,000', false],
  ])('가격 %s → 오류 %s', (price, hasError) => {
    expect(checkProduct({ ...VALID, price }).price !== undefined).toBe(hasError)
  })

  it.each([
    ['0', false],
    ['100,000', false],
    ['100,001', true],
  ])('배송비 %s → 오류 %s', (shippingFee, hasError) => {
    expect(checkProduct({ ...VALID, shippingFee }).shippingFee !== undefined).toBe(hasError)
  })

  it('이름은 공백을 지우고 1~100자', () => {
    expect(checkProduct({ ...VALID, name: '   ' }).name).toBeDefined()
    expect(checkProduct({ ...VALID, name: '가'.repeat(100) }).name).toBeUndefined()
    expect(checkProduct({ ...VALID, name: '가'.repeat(101) }).name).toBeDefined()
  })
})

describe('toProductInput, valuesOf', () => {
  it('보낼 때는 숫자(원)와 공백을 지운 이름', () => {
    expect(toProductInput({ ...VALID, name: ' 테스트 지갑 ' })).toEqual({
      name: '테스트 지갑',
      categoryId: 1,
      price: 30000,
      shippingFee: 3000,
    })
  })

  it('목록 한 줄로 수정 창 값을 채운다 (금액은 쉼표)', () => {
    const product: SellerProduct = {
      productId: 100,
      name: '테스트 지갑',
      categoryId: 2,
      categoryName: '잡화',
      price: 1_234_000,
      shippingFee: 0,
      status: 'ON_SALE',
      mainImageUrl: null,
      createdAt: '2026-12-08T10:00:00',
    }
    expect(valuesOf(product)).toEqual({ name: '테스트 지갑', categoryId: '2', price: '1,234,000', shippingFee: '0' })
  })
})

describe('checkImageFile (화면 미리 검사)', () => {
  function file(type: string, size: number): File {
    const f = new File(['x'], 'test', { type })
    Object.defineProperty(f, 'size', { value: size })
    return f
  }

  it('JPEG·PNG·WebP이고 5MB 이하면 통과', () => {
    expect(checkImageFile(file('image/jpeg', 1000))).toBeNull()
    expect(checkImageFile(file('image/webp', 5 * 1024 * 1024))).toBeNull()
  })

  it('SVG·GIF는 막고, 5MB를 넘으면 막는다', () => {
    expect(checkImageFile(file('image/svg+xml', 1000))).toMatch(/JPEG, PNG, WebP/)
    expect(checkImageFile(file('image/gif', 1000))).toMatch(/JPEG, PNG, WebP/)
    expect(checkImageFile(file('image/png', 5 * 1024 * 1024 + 1))).toMatch(/5MB/)
  })
})

describe('productFieldOfServer', () => {
  it('아는 칸만', () => {
    expect(productFieldOfServer('price')).toBe('price')
    expect(productFieldOfServer('mainImageId')).toBeNull()
  })
})