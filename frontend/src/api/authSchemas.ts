import { z } from 'zod'
import { idSchema } from './envelope'

/**
 * 인증 응답 모양 (api.md 4.1~4.2-1). zod 스키마 한 곳에 쓰고, 타입은 z.infer로 꺼낸다 (envelope.ts 주석).
 * http.ts(재발급)와 auth.ts(로그인 등)가 함께 쓰므로 따로 둔다 (두 파일이 서로를 가져오지 않게)
 */

export const memberSummarySchema = z.object({
  memberId: idSchema,
  nickname: z.string(),
})
export type MemberSummary = z.infer<typeof memberSummarySchema>

export const tokenResponseSchema = z.object({
  accessToken: z.string().min(1),
  expiresIn: z.number().int(),
  member: memberSummarySchema,
})
export type TokenResponse = z.infer<typeof tokenResponseSchema>

export const adminSummarySchema = z.object({
  adminId: idSchema,
  name: z.string(),
})
export type AdminSummary = z.infer<typeof adminSummarySchema>

export const adminTokenResponseSchema = z.object({
  accessToken: z.string().min(1),
  expiresIn: z.number().int(),
  admin: adminSummarySchema,
})

/** 판매자 상태 (백엔드 SellerStatus). STOPPED·WITHDRAWN은 P2 */
export const sellerStatusSchema = z.enum(['PENDING', 'APPROVED', 'REJECTED', 'STOPPED', 'WITHDRAWN'])
export type SellerStatus = z.infer<typeof sellerStatusSchema>

/** GET /api/me (api.md 4.2-1). 판매자 메뉴를 보여줄지는 isSeller로만 정한다 */
export const meSchema = z.object({
  memberId: idSchema,
  loginId: z.string().nullable(),
  nickname: z.string(),
  isSeller: z.boolean(),
  sellerStatus: sellerStatusSchema.nullable(),
})
export type Me = z.infer<typeof meSchema>


/** 회원가입 응답 (api.md 4.1-1). 토큰은 주지 않는다 (로그인은 4.1로 따로) */
export const signupResponseSchema = z.object({
  memberId: idSchema,
})

/** 아이디 중복 확인 응답 (api.md 4.1-2) */
export const loginIdExistsSchema = z.object({
  exists: z.boolean(),
})