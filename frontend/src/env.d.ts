/**
 * frontend/.env의 값 (conventions.md 16장 "프론트").
 * VITE_로 시작하는 값은 빌드 결과물에 그대로 들어가 누구나 볼 수 있다. 공개해도 되는 값만 넣는다.
 */
interface ImportMetaEnv {
  /** 백엔드 주소. 비우면 상대 경로 /api (기본, conventions.md 14장) */
  readonly VITE_API_BASE_URL?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}