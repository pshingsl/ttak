import { z } from 'zod'
import { sellerStatusSchema } from './authSchemas'
import { idSchema } from './envelope'
import { get, post } from './http'

/**
 * 판매자 신청 API (api.md 4.3, 4.3-1, FR-SEL-01·02). 로그인한 회원 (아직 판매자가 아니어도 됨).
 *
 * [계좌번호] 요청으로만 보낸다. 응답에는 가린 값(accountNumberMasked)만 온다 (POL-37).
 * 원문은 화면 상태에만 두고, 주소창·저장소·콘솔에 남기지 않는다 (conventions.md 10장)
 */

export interface SellerApplicationInput {
  /** 숫자 10자리 (하이픈은 서버도 지우지만, 화면에서 지우고 보낸다) */
  businessNumber: string
  businessName: string
  account: {
    /** 금융결제원 은행 코드 3자리 (sellerApplyForm.ts의 BANKS에서 고름) */
    bankCode: string
    accountNumber: string
    accountHolder: string
  }
}

/** 신청 응답 (api.md 4.3). 계좌번호는 가린 값만 */
export const sellerApplicationResultSchema = z.object({
  sellerId: idSchema,
  status: sellerStatusSchema,
  accountNumberMasked: z.string(),
})

/** 내 신청 상태 (api.md 4.3-1). 반려면 rejectReason이 있다 */
export const mySellerApplicationSchema = z.object({
  sellerId: idSchema,
  status: sellerStatusSchema,
  businessNumber: z.string(),
  businessName: z.string(),
  bankCode: z.string(),
  accountNumberMasked: z.string(),
  accountHolder: z.string(),
  rejectReason: z.string().nullable(),
})
export type MySellerApplication = z.infer<typeof mySellerApplicationSchema>

export const sellerApplicationApi = {
  /**
   * 판매자 신청 (api.md 4.3). 반려(REJECTED)된 경우에만 다시 신청할 수 있다.
   * 오류: 형식(400 INVALID_INPUT, fields에 account.accountNumber처럼), 이미 신청함(409 SELLER_ALREADY_APPLIED),
   *       다른 판매자가 쓰는 사업자번호(409 BUSINESS_NUMBER_DUPLICATED), 요청이 너무 많음(429 TOO_MANY_REQUESTS)
   */
  apply: (input: SellerApplicationInput) => post('/seller-applications', sellerApplicationResultSchema, input),

  /** 내 신청 상태 (api.md 4.3-1). 신청한 적 없으면 404 SELLER_NOT_FOUND */
  mine: (signal?: AbortSignal) => get('/seller-applications/me', mySellerApplicationSchema, { signal }),
}