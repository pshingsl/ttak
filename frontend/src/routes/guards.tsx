import { Box, CircularProgress } from '@mui/material'
import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { useAuthStore } from '../stores/authStore'
import SellerRequiredPage from '../pages/SellerRequiredPage'

/**
 * 화면 보호막. 서버가 진짜 권한 검사를 하고(api.md 1.2), 여기는 "로그인 화면으로 보내기"만 한다.
 * 화면을 숨겨도 API를 직접 부를 수 있으므로 보안은 서버가 책임진다.
 *
 * 로그인 화면으로 보낼 때 지금 주소를 returnTo로 넘겨, 로그인 뒤 보던 화면으로 돌아온다.
 */

function Loading() {
  return (
    <Box sx={{ display: 'flex', justifyContent: 'center', py: 8 }}>
      <CircularProgress />
    </Box>
  )
}

function useReturnTo(): string {
  const location = useLocation()
  return encodeURIComponent(location.pathname + location.search)
}

/**
 * 회원만 (구매자·판매자 공통).
 * 앱은 로그인 복원을 기다리지 않고 화면을 그리므로(App.tsx), 여기서 복원이 끝날 때까지(ready) 기다린 뒤 판단한다
 */
export function RequireMember({ children }: { children: ReactNode }) {
  const session = useAuthStore((state) => state.session)
  const ready = useAuthStore((state) => state.ready)
  const returnTo = useReturnTo()
  if (!ready) {
    return <Loading />
  }
  if (session?.kind !== 'MEMBER') {
    return <Navigate to={`/login?returnTo=${returnTo}`} replace />
  }
  return children
}

/** 승인된 판매자만. /api/me의 isSeller로 판단 (api.md 4.2-1). 아니면 안내 화면 */
export function RequireSeller({ children }: { children: ReactNode }) {
  const session = useAuthStore((state) => state.session)
  if (session?.kind !== 'MEMBER') {
    return null // RequireMember 안에서만 쓴다
  }
  if (session.me === null) {
    return <Loading />
  }
  if (!session.me.isSeller) {
    return <SellerRequiredPage sellerStatus={session.me.sellerStatus} />
  }
  return children
}

/**
 * 관리자만. 관리자는 새로고침하면 토큰이 없어져 다시 로그인한다 (F-0 결정 A).
 * 30분이 지나 401을 받아도 http.ts가 로그인 상태를 지워서 여기로 온다.
 * 관리자는 복원하지 않으므로 ready를 기다리지 않는다
 */
export function RequireAdmin({ children }: { children: ReactNode }) {
  const session = useAuthStore((state) => state.session)
  const returnTo = useReturnTo()
  if (session?.kind !== 'ADMIN') {
    return <Navigate to={`/admin/login?returnTo=${returnTo}`} replace />
  }
  return children
}

export { Loading }