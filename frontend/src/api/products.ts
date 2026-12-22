import { z } from 'zod'
import { idSchema, pageSchema, wonSchema } from './envelope'
import { get } from './http'

/**
 * 상품 공개 API (api.md 4.6, 4.6-1, 4.6-2). 로그인 없이 부른다 (api.md 1.1 공개 API).
 * 응답 모양은 여기 zod 스키마 한 곳에만 쓰고, 타입은 z.infer로 꺼낸다 (conventions.md 14장).
 */

/** 카테고리 한 줄 (백엔드 CategoryResponse) */
export const categorySchema = z.object({
  categoryId: idSchema,
  code: z.string(),
  name: z.string(),
})
export type Category = z.infer<typeof categorySchema>

/**
 * 공개 상품 (백엔드 PublicProductResponse). 목록의 한 줄과 상세가 같은 모양이다.
 * mainImageUrl은 이미지가 없으면 null (판매자가 대표 이미지를 안 올렸을 때)
 */
export const productSchema = z.object({
  productId: idSchema,
  name: z.string(),
  categoryId: idSchema,
  categoryName: z.string(),
  price: wonSchema,
  shippingFee: wonSchema,
  mainImageUrl: z.string().nullable(),
  sellerName: z.string(),
})
export type Product = z.infer<typeof productSchema>

const productPageSchema = pageSchema(productSchema)

/** 목록 검색 조건. page는 API 기준(0부터). 화면 주소의 page(1부터)는 productSearch.ts가 바꾼다 */
export interface ProductSearch {
  categoryId: number | null
  keyword: string | null
  page: number
  size: number
}

export const productApi = {
  /** 상품 목록. 판매 중이고 판매자가 승인된 상품만, 최신순 (api.md 4.6) */
  search: (search: ProductSearch, signal?: AbortSignal) =>
    get('/products', productPageSchema, {
      // null인 조건은 보내지 않는다 (빈 문자열을 보내면 서버가 400을 준다: keyword 1~50자)
      params: {
        categoryId: search.categoryId ?? undefined,
        keyword: search.keyword ?? undefined,
        page: search.page,
        size: search.size,
      },
      signal,
    }),

  /** 상품 상세. 없거나 판매 중이 아니면 404 PRODUCT_NOT_FOUND (api.md 4.6-1) */
  detail: (productId: number, signal?: AbortSignal) => get(`/products/${productId}`, productSchema, { signal }),

  /** 카테고리 목록. ID 순서, 페이징 없음 (api.md 4.6-2) */
  categories: (signal?: AbortSignal) => get('/categories', z.array(categorySchema), { signal }),
}