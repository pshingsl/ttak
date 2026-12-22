# 딱 프론트엔드

React 19 + TypeScript + Vite. 버전과 이유는 `docs/tech-stack.md` 3장, 규칙은 `docs/conventions.md` 14장.

## 실행

```powershell
cd C:\develop\ttak\frontend
npm ci          # 처음 한 번 (package-lock.json 그대로 설치)
npm run dev     # http://localhost:5173
```

백엔드(http://localhost:8080)가 켜져 있어야 로그인이 됩니다 (IntelliJ 또는 `docker compose up`).
화면은 API를 `/api`로 부르고, Vite가 백엔드로 넘깁니다.

| 명령 | 내용 |
|---|---|
| `npm run lint` | oxlint (타입 정보 검사 포함, `any` 금지) |
| `npm run typecheck` | TypeScript 검사 |
| `npm test` | Vitest |
| `npm run build` | 배포용 빌드 (`dist/`) |

## 폴더

| 폴더 | 내용 |
|---|---|
| `src/api/` | API 호출 (axios) + 응답 zod 스키마. 화면에서 axios를 직접 부르지 않는다 |
| `src/auth/` | 로그인·로그아웃·로그인 복원 |
| `src/stores/` | Zustand (로그인 정보처럼 화면에만 있는 상태) |
| `src/routes/` | 화면 주소, 권한별 보호막 |
| `src/layouts/` | 화면 틀 (구매자·판매자, 관리자) |
| `src/pages/` | 화면. 기능별 하위 폴더 (`products/` 등) |
| `src/components/` | 여러 화면이 같이 쓰는 조각 (상품 이미지, 오류 안내) |
| `src/hooks/` | 공통 훅 (`useApiQuery`: 조회 API 부르기) |
| `src/utils/` | 표시용 함수 (금액, 날짜) |