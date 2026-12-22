import { authApi, type LoginRequest, type SignupRequest } from '../api/auth'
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
      // 복원이 넣은 토큰. 실패했을 때 "복원이 넣은 로그인"만 지우기 위해 기억한다
      let restoredToken: string | null = null
      try {
        const refreshed = await refreshCoordinator.refresh()
        // [복원 중에 직접 로그인한 경우] 앱은 복원을 기다리지 않고 화면을 그리므로(App.tsx, F-1-1),
        // 서버가 느리면 복원이 끝나기 전에 로그인 화면에서 로그인할 수 있다. 그 로그인을 덮어쓰지 않는다
        if (refreshed && useAuthStore.getState().session === null) {
          restoredToken = refreshed.accessToken
          useAuthStore.getState().setMember(refreshed.accessToken, refreshed.member)
          await loadMe()
        }
      } catch {
        // 서버가 꺼져 있어도 화면은 열려야 한다 (로그인 안 된 상태로).
        // 단, 지우는 것은 복원이 넣은 로그인뿐이다 (그사이 직접 로그인했으면 그대로 둠)
        const session = useAuthStore.getState().session
      if (restoredToken !== null && session?.accessToken === restoredToken) {
          useAuthStore.getState().clear()
        }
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

/**
 * 회원가입 뒤 바로 로그인 (F-1-2 결정: 가입 후 자동 로그인).
 * 가입 API는 토큰을 주지 않으므로(api.md 4.1-1) 같은 아이디·비밀번호로 로그인 API를 이어서 부른다.
 *
 * 돌려주는 값
 *  - 'LOGGED_IN':        가입과 로그인 모두 성공
 *  - 'SIGNED_UP_ONLY':   가입은 됐는데 로그인이 실패함 (요청 수 제한 429, 서버 일시 오류 등).
 *                        가입은 이미 된 것이라 오류로 던지지 않는다. 화면은 로그인 화면으로 보내 다시 로그인하게 한다
 * 가입 자체가 실패하면(아이디 중복, 입력 오류) ApiError를 던진다
 */
export async function signupAndLogin(request: SignupRequest): Promise<'LOGGED_IN' | 'SIGNED_UP_ONLY'> {
  await authApi.signup(request)
  try {
    await loginMember({ loginId: request.loginId, password: request.password })
    return 'LOGGED_IN'
  } catch {
    // 로그인은 됐고 내 정보(/api/me)만 실패했으면 로그인된 것으로 본다 (판매자 메뉴만 늦게 뜸)
    return useAuthStore.getState().session?.kind === 'MEMBER' ? 'LOGGED_IN' : 'SIGNED_UP_ONLY'
  }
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