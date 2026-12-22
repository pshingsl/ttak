/**
 * frontend/.env의 값 (conventions.md 16장 "프론트").
 * VITE_로 시작하는 값은 빌드 결과물에 그대로 들어가 누구나 볼 수 있다. 공개해도 되는 값만 넣는다.
 */
interface ImportMetaEnv {
  /** 백엔드 주소. 비우면 상대 경로 /api (기본, conventions.md 14장) */
  readonly VITE_API_BASE_URL?: string
    /**
   * Toss 결제창 **클라이언트 키**(test_ck_…, 공개 키). 백엔드 TOSS_SECRET_KEY(test_sk_…)와 같은 상점의 짝이어야 한다.
   * 시크릿 키는 절대 여기에 넣지 않는다 (넣으면 Toss SDK도 INSECURE_KEY_USAGE로 막는다)
   */
  readonly VITE_TOSS_CLIENT_KEY?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}