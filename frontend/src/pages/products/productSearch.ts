import { z } from 'zod'
import type { ProductSearch } from '../../api/products'

/**
 * 상품 목록의 검색 조건 ↔ 주소창 (F-1 결정: 검색 조건은 URL에 둔다).
 * 예: /?categoryId=1&keyword=지갑&page=2
 * 새로고침·뒤로 가기·링크 공유를 해도 같은 결과가 나온다.
 *
 * [주소의 page는 1부터] 사람이 보는 주소라 1부터 쓰고, API를 부를 때만 0부터로 바꾼다 (api.md 1.5).
 * [주소 값은 믿지 않는다] 사용자가 주소를 마음대로 고칠 수 있으므로 zod로 확인하고,
 * 틀린 값은 오류 대신 "조건 없음"으로 본다 (conventions.md 14장: 밖에서 온 값은 unknown으로 받아 좁힌다).
 */

/** 한 페이지 상품 수 (api.md 1.5 기본값과 같게) */
export const PRODUCT_PAGE_SIZE = 20

/** 검색어 최대 길이 (api.md 4.6: 앞뒤 공백을 지우고 1~50자) */
export const KEYWORD_MAX_LENGTH = 50

/** 화면이 쓰는 검색 조건. page는 1부터 */
export interface ProductFilter {
  categoryId: number | null
  keyword: string | null
  page: number
}

const positiveInt = z.coerce.number().int().positive()

/** 주소창 → 검색 조건. 틀린 값(categoryId=abc, page=-1, 빈 검색어)은 없는 것으로 본다 */
export function parseProductFilter(params: URLSearchParams): ProductFilter {
  const categoryId = positiveInt.safeParse(params.get('categoryId') ?? undefined)
  const page = positiveInt.safeParse(params.get('page') ?? undefined)
  return {
    categoryId: categoryId.success ? categoryId.data : null,
    keyword: normalizeKeyword(params.get('keyword')),
    page: page.success ? page.data : 1,
  }
}

/** 검색 조건 → 주소창. 기본값(조건 없음, 1페이지)은 주소에 쓰지 않아 주소를 짧게 둔다 */
export function toSearchParams(filter: ProductFilter): URLSearchParams {
  const params = new URLSearchParams()
  if (filter.categoryId !== null) {
    params.set('categoryId', String(filter.categoryId))
  }
  if (filter.keyword !== null) {
    params.set('keyword', filter.keyword)
  }
  if (filter.page > 1) {
    params.set('page', String(filter.page))
  }
  return params
}

/** 검색 조건 → API 요청 (page를 0부터로) */
export function toProductSearch(filter: ProductFilter): ProductSearch {
  return {
    categoryId: filter.categoryId,
    keyword: filter.keyword,
    page: filter.page - 1,
    size: PRODUCT_PAGE_SIZE,
  }
}

/**
 * 검색어 정리: 앞뒤 공백을 지우고, 비었으면 null(검색 안 함), 50자를 넘으면 50자까지.
 * 서버는 빈 검색어·50자 초과에 400을 주므로(api.md 4.6) 보내기 전에 맞춘다
 */
export function normalizeKeyword(value: string | null): string | null {
  const trimmed = value?.trim() ?? ''
  if (trimmed === '') {
    return null
  }
  return trimmed.slice(0, KEYWORD_MAX_LENGTH)
}