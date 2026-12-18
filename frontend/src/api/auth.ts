import { z } from 'zod'
import { adminTokenResponseSchema, meSchema, tokenResponseSchema } from './authSchemas'
import { get, post } from './http'

/**
 * 인증 API (api.md 3.1, 4.1~4.2-1). 화면은 이 함수들을 직접 부르지 않고 auth/session.ts를 쓴다.
 * 응답 모양은 authSchemas.ts
 */

export interface LoginRequest {
  loginId: string
  password: string
}

export const authApi = {
  /** 회원 로그인. Refresh Token은 응답 쿠키로 온다 (HttpOnly라 화면에서 보이지 않음) */
  login: (request: LoginRequest) => post('/auth/login', tokenResponseSchema, request),

  /** 관리자 로그인. Refresh Token 없음 (30분) */
  adminLogin: (request: LoginRequest) => post('/auth/admin/login', adminTokenResponseSchema, request),

  /** 로그아웃. 쿠키의 Refresh Token을 무효화한다 (Access Token이 만료돼도 부를 수 있음) */
  logout: () => post('/auth/logout', z.null()),

  /** 내 정보 (판매자 여부). 로그인 직후와 SELLER_NOT_APPROVED를 받았을 때 부른다 */
  me: () => get('/me', meSchema),
}