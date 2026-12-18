authStore.ts

import { create } from 'zustand'
import type { AdminSummary, Me, MemberSummary } from '../api/authSchemas'

/**
 * 로그인 상태 (conventions.md 14장: Zustand에는 화면에만 있는 상태만).
 *
 * [Access Token은 메모리에만] localStorage·sessionStorage에 두지 않는다.
 * 사이트에 스크립트가 심겨도(XSS) 저장소에서 토큰을 빼 갈 수 없게 하기 위해서다.
 *  - 회원: 새로고침하면 사라지지만, 앱이 켜질 때 Refresh Token 쿠키(HttpOnly)로 다시 받는다 (session.ts restoreSession)
 *  - 관리자: Refresh Token이 없어서(6-1 결정) 새로고침하면 다시 로그인한다 (F-0 결정 A).
 *    관리자 Refresh Token(HttpOnly 쿠키, 짧은 수명)은 F-3 직전에 백엔드에 추가한다 (F-0 결정 C)
 *
 * 한 탭에는 회원 또는 관리자 중 하나만 로그인돼 있다.
 * 회원·관리자·내 정보의 모양은 api/authSchemas.ts의 zod 스키마에서 꺼낸 타입이다.
 */

export interface MemberSummary {
  memberId: number
  nickname: string
}

export interface AdminSummary {
  adminId: number
  name: string
}

/** GET /api/me (api.md 4.2-1). 판매자 메뉴를 보여줄지는 isSeller로만 정한다 */
export interface Me {
  memberId: number
  loginId: string | null
  nickname: string
  isSeller: boolean
  sellerStatus: string | null
}

export interface MemberSession {
  kind: 'MEMBER'
  accessToken: string
  member: MemberSummary
  /** /api/me를 받기 전에는 null */
  me: Me | null
}

export interface AdminSession {
  kind: 'ADMIN'
  accessToken: string
  admin: AdminSummary
}

export type Session = MemberSession | AdminSession

interface AuthState {
  session: Session | null
  /** 앱이 켜질 때 로그인 복원 시도가 끝났는가. 끝나기 전에는 "로그인 안 됨"으로 판단하지 않는다 */
  ready: boolean
  setMember: (accessToken: string, member: MemberSummary) => void
  setMe: (me: Me) => void
  setAdmin: (accessToken: string, admin: AdminSummary) => void
  /** 재발급으로 토큰만 바뀜 (회원 정보와 /api/me 결과는 그대로) */
  replaceAccessToken: (accessToken: string) => void
  clear: () => void
  markReady: () => void
}

export const useAuthStore = create<AuthState>()((set) => ({
  session: null,
  ready: false,
  setMember: (accessToken, member) => set({ session: { kind: 'MEMBER', accessToken, member, me: null } }),
  setMe: (me) =>
    set((state) => (state.session?.kind === 'MEMBER' ? { session: { ...state.session, me } } : state)),
  setAdmin: (accessToken, admin) => set({ session: { kind: 'ADMIN', accessToken, admin } }),
  replaceAccessToken: (accessToken) =>
    set((state) => (state.session ? { session: { ...state.session, accessToken } } : state)),
  clear: () => set({ session: null }),
  markReady: () => set({ ready: true }),
}))