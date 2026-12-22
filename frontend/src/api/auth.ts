import { z } from 'zod'
import {
  adminTokenResponseSchema,
  loginIdExistsSchema,
  meSchema,
  signupResponseSchema,
  tokenResponseSchema,
} from './authSchemas'
import { get, post } from './http'

/**
 * 인증 API (api.md 3.1, 4.1~4.2-1). 화면은 이 함수들을 직접 부르지 않고 auth/session.ts를 쓴다.
 * 응답 모양은 authSchemas.ts
 */

export interface LoginRequest {
  loginId: string
  password: string
}

export interface SignupRequest {
  loginId: string
  password: string
  nickname: string
}

export interface SignupRequest {
  loginId: string
  password: string
  nickname: string
}

export const authApi = {
  /** 회원 로그인. Refresh Token은 응답 쿠키로 온다 (HttpOnly라 화면에서 보이지 않음) */
  login: (request: LoginRequest) => post('/auth/login', tokenResponseSchema, request),

  /** 회원가입. 응답은 memberId만 (api.md 4.1-1). 이미 쓰는 아이디면 409 LOGIN_ID_DUPLICATED */
  signup: (request: SignupRequest) => post('/auth/signup', signupResponseSchema, request),

  /**
   * 아이디 중복 확인 (api.md 4.1-2). 형식이 틀린 아이디는 400이므로 형식을 먼저 확인한 뒤 부른다.
   * 인증 API 요청 수 제한(IP별 1분 20회)에 같이 세어진다
   */
  loginIdExists: (loginId: string, signal?: AbortSignal) =>
    get(`/auth/login-ids/${encodeURIComponent(loginId)}/exists`, loginIdExistsSchema, { signal }),

  /** 관리자 로그인. Refresh Token 없음 (30분) */
  adminLogin: (request: LoginRequest) => post('/auth/admin/login', adminTokenResponseSchema, request),

  /** 로그아웃. 쿠키의 Refresh Token을 무효화한다 (Access Token이 만료돼도 부를 수 있음) */
  logout: () => post('/auth/logout', z.null()),

  /** 내 정보 (판매자 여부). 로그인 직후와 SELLER_NOT_APPROVED를 받았을 때 부른다 */
  me: () => get('/me', meSchema),
}