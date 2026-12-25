import { z } from 'zod'
import { idSchema, localDateTimeSchema, pageSchema, wonSchema } from './envelope'
import { del, get, patch, post, put } from './http'

/**
 * 판매자 상품 관리 API (api.md 4.5, 4.5-1, 4.5-2, FR-PRD-01·02·05). 승인된 판매자만 (/api/seller/**).
 * 판매자가 아니게 되면 모든 요청이 403 SELLER_NOT_APPROVED (http.ts가 내 정보를 다시 받는다).
 */

/** 내 상품 상태. 삭제한 상품(DELETED)은 판매자에게도 오지 않는다 (api.md 4.5-2) */
export const sellerProductStatusSchema = z.enum(['ON_SALE', 'STOPPED'])
export type SellerProductStatus = z.infer<typeof sellerProductStatusSchema>

export const sellerProductSchema = z.object({
  productId: idSchema,
  name: z.string(),
  categoryId: idSchema,
  categoryName: z.string(),
  price: wonSchema,
  shippingFee: wonSchema,
  status: sellerProductStatusSchema,
  /** /images/products/... 상대 주소. 이미지 없이 만든 예전 상품이면 null */
  mainImageUrl: z.string().nullable(),
  createdAt: localDateTimeSchema,
})
export type SellerProduct = z.infer<typeof sellerProductSchema>

/** 이미지 업로드 응답 (api.md 4.5-1) */
export const productImageSchema = z.object({ imageId: idSchema, imageUrl: z.string() })
export type UploadedImage = z.infer<typeof productImageSchema>

const productIdSchema = z.object({ productId: idSchema })
const productStatusResultSchema = z.object({ productId: idSchema, status: z.string() })

/** 수정에 보내는 값 (PUT이라 모두 보낸다. 이미지·상태는 바꾸지 않음) */
export interface ProductUpdateInput {
  name: string
  categoryId: number
  price: number
  shippingFee: number
}

/** 등록에 보내는 값: 수정 값 + 먼저 올린 이미지 (api.md 4.5) */
export interface ProductCreateInput extends ProductUpdateInput {
  mainImageId: number
}

/**
 * 이미지 업로드 제한 시간. 5MB를 느린 휴대폰 회선(약 2Mbps)으로 올리면 20초쯤 걸린다.
 * 기본 10초면 올리는 중에 끊겨서 따로 30초를 준다
 */
const IMAGE_UPLOAD_TIMEOUT_MS = 30_000

export const sellerProductApi = {
  /** 내 상품 목록 (api.md 4.5-2). 삭제한 상품은 빼고 최신순. status 없으면 판매 중·중지 모두 */
  list: (status: SellerProductStatus | null, page: number, size: number, signal?: AbortSignal) =>
    get('/seller/products', pageSchema(sellerProductSchema), {
      params: { status: status ?? undefined, page, size },
      signal,
    }),

  /**
   * 이미지 업로드 (api.md 4.5-1). multipart/form-data, 칸 이름 file.
   * 오류: 5MB 초과(400 IMAGE_TOO_LARGE), JPEG·PNG·WebP가 아님(400 IMAGE_TYPE_NOT_ALLOWED. 서버는 파일 앞부분으로 판단)
   * Content-Type은 axios가 FormData를 보고 경계 문자열까지 붙여 정한다 (직접 넣으면 경계가 빠져 서버가 못 읽음)
   */
  uploadImage: (file: File) => {
    const form = new FormData()
    form.append('file', file)
    return post('/seller/product-images', productImageSchema, form, { timeout: IMAGE_UPLOAD_TIMEOUT_MS })
  },

  /**
   * 상품 등록 (api.md 4.5). 응답 201 { productId }.
   * 오류: 형식(400 INVALID_INPUT), 없는 카테고리(404 CATEGORY_NOT_FOUND), 이미지를 못 씀(404 IMAGE_NOT_FOUND: 이미 다른 상품에 씀 등),
   *       데모 판매자 상품 20개(409 DEMO_PRODUCT_LIMIT)
   */
  create: (input: ProductCreateInput) => post('/seller/products', productIdSchema, input),

  /** 상품 수정 (api.md 4.5-2). 오류: 형식(400), 없거나 남의 상품(404 PRODUCT_NOT_FOUND), 없는 카테고리(404) */
  update: (productId: number, input: ProductUpdateInput) =>
    put(`/seller/products/${productId}`, productStatusResultSchema, input),

  /**
   * 판매 중지·재개 (api.md 4.5-2). 같은 상태로 다시 보내도 200.
   * 오류: 데모 기본 상품 중지(409 DEMO_PRODUCT_PROTECTED), 없거나 삭제됨(404 PRODUCT_NOT_FOUND)
   */
  changeStatus: (productId: number, status: SellerProductStatus) =>
    patch(`/seller/products/${productId}/status`, productStatusResultSchema, { status }),

  /** 삭제 (api.md 4.5-2). 되돌릴 수 없다. 주문 내역에는 남는다. 오류: 데모 기본 상품(409 DEMO_PRODUCT_PROTECTED) */
  remove: (productId: number) => del(`/seller/products/${productId}`, productStatusResultSchema),
}