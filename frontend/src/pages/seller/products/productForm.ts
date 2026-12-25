import type { ProductUpdateInput, SellerProduct } from '../../../api/sellerProducts.ts'

/**
 * 상품 등록·수정 입력 규칙 (api.md 4.5, 4.5-2, conventions.md 9장 입력값 범위). 백엔드 Product 상수와 **똑같이** 맞춘다.
 * 서버 규칙이 바뀌면 여기와 productForm.test.ts를 같이 바꾼다.
 *
 *  - 이름: 앞뒤 공백을 지우고 1~100자
 *  - 카테고리: 목록에서 고른다 (GET /api/categories)
 *  - 가격: 100원 ~ 1억 원. 배송비: 0원(무료배송) ~ 10만 원
 *  - 금액 칸은 숫자만 들어가고 쉼표를 자동으로 넣는다 (F-2-2 결정). 보낼 때는 숫자(원)
 *  - 이미지(등록만): 5MB 이하, JPEG·PNG·WebP. 화면 검사는 파일 종류(MIME)로 미리 걸러 주는 것뿐이고,
 *    진짜 검사는 서버가 파일 앞부분으로 한다 (api.md 4.5-1 S-03)
 *
 * [금액] 화면에서 금액을 계산하지 않는다. 입력한 숫자를 그대로 보낸다 (conventions.md 14장)
 */

export type ProductField = 'name' | 'categoryId' | 'price' | 'shippingFee'
/** 칸의 화면 값 (금액은 쉼표가 들어간 글자, 카테고리는 고른 ID 글자) */
export type ProductValues = Record<ProductField, string>
export type ProductErrors = Partial<Record<ProductField, string>>

export const EMPTY_PRODUCT: ProductValues = { name: '', categoryId: '', price: '', shippingFee: '' }

export const NAME_MAX = 100
export const MIN_PRICE = 100
export const MAX_PRICE = 100_000_000
export const MIN_SHIPPING_FEE = 0
export const MAX_SHIPPING_FEE = 100_000
/** 1억 원을 쉼표까지 넣은 길이 (100,000,000 = 11자) */
export const PRICE_INPUT_MAX = 11

export const IMAGE_MAX_BYTES = 5 * 1024 * 1024
export const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp'] as const
/** 파일 고르기 창에서 보여줄 종류 (input accept) */
export const IMAGE_ACCEPT = IMAGE_TYPES.join(',')

/** 숫자만 남기고 쉼표를 넣는다. 앞의 0은 지운다(0 하나는 남김). 9자리(1억 = 100,000,000)에서 멈춘다 */
export function formatAmountInput(value: string): string {
  const digits = value.replace(/[^0-9]/g, '').slice(0, 9)
  if (digits === '') {
    return ''
  }
  return Number(digits).toLocaleString('ko-KR')
}

/** 쉼표 글자 → 숫자. 비었으면 null */
export function parseAmount(value: string): number | null {
  const digits = value.replace(/[^0-9]/g, '')
  return digits === '' ? null : Number(digits)
}

export function checkProduct(values: ProductValues): ProductErrors {
  const errors: ProductErrors = {}

  const name = values.name.trim()
  if (name === '') {
    errors.name = '상품 이름을 입력해 주세요'
  } else if (name.length > NAME_MAX) {
    errors.name = `상품 이름은 ${NAME_MAX}자 이하로 입력해 주세요`
  }

  if (values.categoryId === '') {
    errors.categoryId = '카테고리를 골라 주세요'
  }

  const price = parseAmount(values.price)
  if (price === null) {
    errors.price = '가격을 입력해 주세요'
  } else if (price < MIN_PRICE || price > MAX_PRICE) {
    errors.price = '가격은 100원 이상 1억 원 이하로 입력해 주세요'
  }

  const fee = parseAmount(values.shippingFee)
  if (fee === null) {
    // 비워 두면 0원으로 보지 않는다 (api.md 4.5: 무료배송은 0을 직접 입력)
    errors.shippingFee = '배송비를 입력해 주세요 (무료배송은 0)'
  } else if (fee < MIN_SHIPPING_FEE || fee > MAX_SHIPPING_FEE) {
    errors.shippingFee = '배송비는 0원 이상 10만 원 이하로 입력해 주세요'
  }

  return errors
}

/** 서버로 보낼 값. checkProduct가 통과한 뒤에만 부른다 */
export function toProductInput(values: ProductValues): ProductUpdateInput {
  return {
    name: values.name.trim(),
    categoryId: Number(values.categoryId),
    price: parseAmount(values.price) ?? 0,
    shippingFee: parseAmount(values.shippingFee) ?? 0,
  }
}

/** 목록의 한 줄로 수정 창을 채운다 */
export function valuesOf(product: SellerProduct): ProductValues {
  return {
    name: product.name,
    categoryId: String(product.categoryId),
    price: formatAmountInput(String(product.price)),
    shippingFee: formatAmountInput(String(product.shippingFee)),
  }
}

/** 서버 오류의 칸 이름(api.md 4.5: price 등)을 화면 칸으로. 모르는 칸이면 null */
export function productFieldOfServer(field: string): ProductField | null {
  return field === 'name' || field === 'categoryId' || field === 'price' || field === 'shippingFee' ? field : null
}

/** 고른 이미지 파일을 미리 검사한다. 맞으면 null, 아니면 안내 문장 */
export function checkImageFile(file: File): string | null {
  if (!(IMAGE_TYPES as readonly string[]).includes(file.type)) {
    return 'JPEG, PNG, WebP 이미지만 올릴 수 있습니다'
  }
  if (file.size > IMAGE_MAX_BYTES) {
    return '이미지는 5MB 이하만 올릴 수 있습니다'
  }
  return null
}

/** 서버 이미지 오류 문장 (api.md 4.5-1) */
export function imageErrorMessage(code: string): string | null {
  switch (code) {
    case 'IMAGE_TOO_LARGE':
      return '이미지는 5MB 이하만 올릴 수 있습니다'
    case 'IMAGE_TYPE_NOT_ALLOWED':
      return 'JPEG, PNG, WebP 이미지만 올릴 수 있습니다 (파일 내용이 이미지가 아닙니다)'
    case 'IMAGE_NOT_FOUND':
      return '이미지를 다시 올려 주세요 (이미 다른 상품에 쓴 이미지이거나 찾을 수 없습니다)'
    default:
      return null
  }
}