import { authApi, type LoginRequest } from '../api/auth'
import { onSellerStatusChanged, refreshCoordinator } from '../api/http'
import { useAuthStore } from '../stores/authStore'

/**
 * 로그인·로그아웃·복원 (화면은 이 함수들만 부른다).
 * 토큰은 메모리(authStore)에만 둔다. 이유는 authStore.ts 주석.
 */

let restoring: Promise<void> | null = null

/**
 * 앱이 켜질 때 한 번: Refresh Token 쿠키가 살아 있으면 회원 로그인을 되살린다 (새로고침해도 로그인 유지).
 * 쿠키가 없거나 만료면 로그인 안 된 상태로 시작한다. 관리자는 되살리지 않는다 (F-0 결정 A).
 *
 * [한 번만] 개발 모드의 StrictMode는 useEffect를 두 번 실행한다. 두 번째 호출은 첫 번째 것을 같이 기다린다
 * (conventions.md 14장의 Ticksy 경험: 같은 요청이 두 번 나감)
 */
export function restoreSession(): Promise<void> {
  if (restoring === null) {
    restoring = (async () => {
      try {
        const refreshed = await refreshCoordinator.refresh()
        if (refreshed) {
          useAuthStore.getState().setMember(refreshed.accessToken, refreshed.member)
          await loadMe()
        }
      } catch {
        // 서버가 꺼져 있어도 화면은 열려야 한다 (로그인 안 된 상태로)
        useAuthStore.getState().clear()
      } finally {
        useAuthStore.getState().markReady()
      }
    })()
  }
  return restoring
}

export async function loginMember(request: LoginRequest): Promise<void> {
  const token = await authApi.login(request)
  useAuthStore.getState().setMember(token.accessToken, token.member)
  await loadMe()
}

export async function loginAdmin(request: LoginRequest): Promise<void> {
  const token = await authApi.adminLogin(request)
  useAuthStore.getState().setAdmin(token.accessToken, token.admin)
}

/**
 * 로그아웃. 회원은 서버에 알려 Refresh Token 쿠키를 무효화한다. 서버 호출이 실패해도 화면에서는 로그아웃한다
 * (쿠키는 14일 뒤 만료되고, 다음 로그인 때 새로 발급됨)
 */
export async function logout(): Promise<void> {
  const session = useAuthStore.getState().session
  try {
    if (session?.kind === 'MEMBER') {
      await authApi.logout()
    }
  } finally {
    useAuthStore.getState().clear()
  }
}

/** /api/me를 다시 받아 판매자 메뉴를 맞춘다 */
export async function loadMe(): Promise<void> {
  const me = await authApi.me()
  useAuthStore.getState().setMe(me)
}

// 판매자 API가 SELLER_NOT_APPROVED(403)를 주면 상태가 바뀐 것이니 내 정보를 다시 받는다 (api.md 4.2-1)
onSellerStatusChanged(() => {
  if (useAuthStore.getState().session?.kind === 'MEMBER') {
    loadMe().catch(() => undefined)
  }
})