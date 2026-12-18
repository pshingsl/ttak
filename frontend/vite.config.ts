import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

/**
 * Vite 설정 (tech-stack.md 3장, conventions.md 14장).
 *
 * [프록시] 화면은 API를 항상 상대 경로(/api)로 부른다. 개발 중에는 Vite가 /api와 /images를
 * 백엔드(localhost:8080)로 넘겨서, 브라우저 입장에서는 같은 주소(localhost:5173)가 된다.
 * 그래서 Refresh Token 쿠키(SameSite=Lax, Path=/api/auth)가 그대로 붙는다 (api.md 6장, 설계 재검토 S-07).
 */
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/images': 'http://localhost:8080',
    },
  },
  test: {
    // F-0은 화면 없이 순수 로직만 시험한다 (토큰 재발급 순서, 금액 표시). DOM이 필요해지면 그때 jsdom을 검토
    environment: 'node',
    include: ['src/**/*.test.ts'],
  },
})