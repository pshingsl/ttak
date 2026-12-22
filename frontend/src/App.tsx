import { useEffect } from 'react'
import { RouterProvider } from 'react-router/dom'
import { restoreSession } from './auth/session'
import { router } from './routes/router'

/**
 * 앱이 켜지면 로그인 복원(Refresh Token 쿠키)을 시작하고, **끝나기를 기다리지 않고** 화면을 그린다 (F-1-1).
 *  - 상품 목록·상세처럼 로그인이 필요 없는 화면은 바로 보인다 (복원이 느리거나 서버가 늦어도)
 *  - 로그인이 필요한 화면은 보호막(RequireMember)이 복원이 끝날 때까지 기다렸다가 판단한다.
 *    기다리지 않으면 새로고침 직후 잠깐 "로그인 안 됨"으로 보여 로그인 화면으로 튕긴다
 *  - 위쪽 막대는 복원 중에는 로그인·로그아웃 버튼을 숨긴다 (잠깐 "로그인" 버튼이 보였다 바뀌지 않게)
 */
export default function App() {
  useEffect(() => {
    void restoreSession()
  }, [])

  return <RouterProvider router={router} />
}