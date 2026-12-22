import axios, { AxiosError, type AxiosRequestConfig, type InternalAxiosRequestConfig } from 'axios'
import type { z } from 'zod'
import { useAuthStore } from '../stores/authStore'
import { tokenResponseSchema, type TokenResponse } from './authSchemas'
import { ApiError, parseData, parseFailure } from './envelope'
import { createRefreshCoordinator } from './refreshCoordinator'

/**
 * 모든 API 호출이 거치는 axios (conventions.md 14장: 컴포넌트에서 axios를 직접 부르지 않는다).
 *  - 주소는 상대 경로 /api (개발 중에는 Vite 프록시, 배포 방식은 S-07에서 정함)
 *  - 요청마다 Access Token을 붙인다
 *  - **응답은 zod 스키마로 검사한 뒤 data만 돌려준다** (모양이 틀리면 INVALID_RESPONSE)
 *  - 회원 토큰이 만료돼 401이면 재발급(한 탭에 하나만)하고 원래 요청을 한 번만 다시 보낸다
 *  - 관리자 토큰이 만료돼 401이면 로그인 상태를 지운다 → 화면 보호막(RequireAdmin)이 로그인 화면으로 보냄
 *  - 실패는 모두 ApiError로 바꿔 던진다 (화면은 error.message를 그대로 보여주면 됨)
 *
 * [any를 쓰지 않는다] axios는 응답 본문 타입을 따로 주지 않으면 any로 준다. 그래서 항상 <unknown>으로 받고
 * zod로 검사해 타입을 얻는다 (conventions.md 14장, oxlint no-unsafe-* 규칙)
 */

const BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api'

/** 결제 승인처럼 오래 걸리는 요청은 호출하는 곳에서 timeout을 따로 준다 */
const DEFAULT_TIMEOUT_MS = 10_000

export const http = axios.create({
  baseURL: BASE_URL,
  timeout: DEFAULT_TIMEOUT_MS,
  withCredentials: true, // Refresh Token 쿠키 (같은 사이트라 없어도 붙지만, 배포 방식이 바뀌어도 되게)
})

/** 토큰을 붙이지도, 401에 재발급하지도 않는 인증 API (로그인·재발급 자체가 401일 수 있어서) */
const AUTH_PATHS = [
  '/auth/login',
  '/auth/refresh',
  '/auth/logout',
  '/auth/admin/login',
  '/auth/signup',
  '/auth/login-ids', // 아이디 중복 확인 (F-1-2). '/auth/login'으로도 걸리지만 우연에 기대지 않게 따로 적는다
]

function isAuthPath(url: string | undefined): boolean {
  return url !== undefined && AUTH_PATHS.some((path) => url.startsWith(path))
}

// ----- 회원 토큰 재발급 (api.md 4.2) -----

/**
 * 재발급 한 번. 401이면 null (쿠키 없음·만료·이미 교체됨). 그 밖의 오류는 던진다.
 * 위의 http가 아니라 axios를 직접 쓴다: http를 쓰면 재발급의 401이 다시 재발급을 부른다.
 */
async function refreshOnce(): Promise<TokenResponse | null> {
  try {
    const response = await axios.post<unknown>(`${BASE_URL}/auth/refresh`, null, {
      withCredentials: true,
      timeout: DEFAULT_TIMEOUT_MS,
    })
    return parseData(response.data, tokenResponseSchema, response.status)
  } catch (error) {
    if (error instanceof AxiosError && error.response?.status === 401) {
      return null
    }
    throw toApiError(error)
  }
}

export const refreshCoordinator = createRefreshCoordinator(refreshOnce)

// ----- 판매자 상태가 바뀐 것 같을 때 (api.md 4.2-1: SELLER_NOT_APPROVED면 /api/me를 다시 부름) -----

let sellerStatusListener: (() => void) | null = null

/** session.ts가 등록한다 (http.ts가 session.ts를 가져오면 서로를 가져오는 순환이 생겨서) */
export function onSellerStatusChanged(listener: () => void): void {
  sellerStatusListener = listener
}

// ----- 요청·응답 가로채기 -----

http.interceptors.request.use((config) => {
  const session = useAuthStore.getState().session
  if (session && !isAuthPath(config.url)) {
    config.headers.Authorization = `Bearer ${session.accessToken}`
  }
  return config
})

/** 재발급 뒤 한 번 다시 보낸 요청 (같은 요청을 두 번 다시 보내지 않게). 요청 설정에 칸을 덧붙이지 않으려고 따로 기억 */
const retriedRequests = new WeakSet<InternalAxiosRequestConfig>()

http.interceptors.response.use(
  (response) => response,
  async (error: unknown) => {
    const apiError = toApiError(error)
    const config = error instanceof AxiosError ? error.config : undefined
    const session = useAuthStore.getState().session

    if (apiError.status === 401 && config && !retriedRequests.has(config) && !isAuthPath(config.url)) {
      if (session?.kind === 'MEMBER') {
        const refreshed = await refreshCoordinator.refresh().catch(() => null)
        if (refreshed) {
          useAuthStore.getState().replaceAccessToken(refreshed.accessToken)
          retriedRequests.add(config)
          return http.request<unknown>(config) // 새 토큰은 요청 가로채기가 붙인다
        }
        useAuthStore.getState().clear()
      } else if (session?.kind === 'ADMIN') {
        useAuthStore.getState().clear() // 관리자는 재발급이 없다 (30분이 지나면 다시 로그인)
      }
    }

    if (apiError.status === 403 && apiError.code === 'SELLER_NOT_APPROVED') {
      sellerStatusListener?.()
    }
    throw apiError
  },
)

/** axios 오류 → ApiError. 서버가 준 에러 본문이 있으면 그 code·message를 쓴다 */
function toApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error
  }
  if (error instanceof AxiosError) {
    if (error.response) {
      const status = error.response.status
      const body: unknown = error.response.data
      return parseFailure(body, status) ?? new ApiError(status, `HTTP_${status}`, '요청을 처리하지 못했습니다')
    }
    if (error.code === AxiosError.ECONNABORTED || error.code === AxiosError.ETIMEDOUT) {
      return new ApiError(0, 'TIMEOUT', '서버 응답이 늦습니다. 잠시 뒤 다시 시도해 주세요')
    }
    return new ApiError(0, 'NETWORK_ERROR', '서버에 연결할 수 없습니다. 잠시 뒤 다시 시도해 주세요')
  }
  return new ApiError(0, 'UNKNOWN', '알 수 없는 오류가 났습니다')
}

// ----- 스키마로 검사하고 data만 꺼내는 함수 (src/api/의 기능별 파일은 이것만 쓴다) -----

export async function get<T>(url: string, schema: z.ZodType<T>, config?: AxiosRequestConfig): Promise<T> {
  const response = await http.get<unknown>(url, config)
  return parseData(response.data, schema, response.status)
}

export async function post<T>(url: string, schema: z.ZodType<T>, body?: unknown, config?: AxiosRequestConfig): Promise<T> {
  const response = await http.post<unknown>(url, body, config)
  return parseData(response.data, schema, response.status)
}

export async function put<T>(url: string, schema: z.ZodType<T>, body?: unknown, config?: AxiosRequestConfig): Promise<T> {
  const response = await http.put<unknown>(url, body, config)
  return parseData(response.data, schema, response.status)
}

export async function patch<T>(url: string, schema: z.ZodType<T>, body?: unknown, config?: AxiosRequestConfig): Promise<T> {
  const response = await http.patch<unknown>(url, body, config)
  return parseData(response.data, schema, response.status)
}

export async function del<T>(url: string, schema: z.ZodType<T>, config?: AxiosRequestConfig): Promise<T> {
  const response = await http.delete<unknown>(url, config)
  return parseData(response.data, schema, response.status)
}