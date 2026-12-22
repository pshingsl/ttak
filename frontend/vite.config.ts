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
    // 순수 로직(.test.ts)은 node에서 빠르게. 화면 테스트(.test.tsx)는 파일 첫 줄에 `// @vitest-environment jsdom`을 써서
    // 가짜 브라우저(jsdom)에서 돌린다 (F-1-4 결정: Testing Library + jsdom)
    environment: 'node',
    include: ['src/**/*.test.ts', 'src/**/*.test.tsx'],
  },
})