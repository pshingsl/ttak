/**
 * Access Token 재발급을 한 탭 안에서 하나로 모은다 (api.md 4.2, conventions.md 14장, 설계 재검토 S-06).
 *
 * [왜 모으는가] 화면 하나가 API 세 개를 동시에 불렀는데 셋 다 401이면, 재발급도 세 번 나간다.
 * 서버는 "이미 교체된 Refresh Token이 10초 넘어서 다시 오면 도난"으로 보고 로그인 묶음 전체를 끊는다.
 * 그래서 진행 중인 재발급이 있으면 새로 보내지 않고 그 결과를 같이 기다린다.
 *
 * [한 번 더 시도] 다른 탭이 먼저 재발급하면, 이 탭의 재발급은 "방금 교체된 토큰"이라 401이지만
 * 브라우저 쿠키는 이미 새 토큰이다. 그래서 401이면 0.5초 뒤 딱 한 번 더 시도한다.
 * 그래도 실패하면 null (로그인 화면으로). 무한히 다시 하지 않는다.
 *
 * 네트워크·화면과 떨어진 순수 로직이라 테스트에서 가짜 함수를 넣어 확인한다 (refreshCoordinator.test.ts).
 */

/** 재발급 한 번. 성공하면 결과, 서버가 401이면 null, 그 밖의 오류는 던진다 */
export type RefreshOnce<T> = () => Promise<T | null>

export interface RefreshCoordinatorOptions {
  /** 첫 시도가 401일 때 다시 시도하기 전 기다리는 시간 (api.md 4.2: 0.5초) */
  retryDelayMs?: number
  /** 테스트에서 기다리지 않게 바꿔 끼운다 */
  sleep?: (ms: number) => Promise<void>
}

export interface RefreshCoordinator<T> {
  /** 진행 중인 재발급이 있으면 그것을, 없으면 새로 시작한 것을 기다린다 */
  refresh(): Promise<T | null>
}

const defaultSleep = (ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms))

export function createRefreshCoordinator<T>(
  refreshOnce: RefreshOnce<T>,
  { retryDelayMs = 500, sleep = defaultSleep }: RefreshCoordinatorOptions = {},
): RefreshCoordinator<T> {
  let inFlight: Promise<T | null> | null = null

  async function run(): Promise<T | null> {
    const first = await refreshOnce()
    if (first !== null) {
      return first
    }
    await sleep(retryDelayMs)
    return refreshOnce()
  }

  return {
    refresh() {
      if (inFlight === null) {
        inFlight = run().finally(() => {
          inFlight = null
        })
      }
      return inFlight
    },
  }
}