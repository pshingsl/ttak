import { useEffect } from 'react'
import { RouterProvider } from 'react-router/dom'
import { restoreSession } from './auth/session'
import { Loading } from './routes/guards'
import { router } from './routes/router'
import { useAuthStore } from './stores/authStore'

/**
 * 앱이 켜지면 먼저 로그인 복원(Refresh Token 쿠키)을 시도하고, 끝난 뒤 화면을 그린다.
 * 기다리지 않으면 새로고침 직후 잠깐 "로그인 안 됨"으로 보여 로그인 화면으로 튕긴다
 */
export default function App() {
  const ready = useAuthStore((state) => state.ready)

  useEffect(() => {
    void restoreSession()
  }, [])

  if (!ready) {
    return <Loading />
  }
  return <RouterProvider router={router} />
}