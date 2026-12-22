import { useCallback, useEffect, useRef, useState } from 'react'
import { ApiError, errorMessage } from '../api/envelope'

/**
 * 화면에서 조회 API를 부르는 공통 훅 (conventions.md 14장: 서버 데이터는 화면 컴포넌트에서 불러 쓴다).
 *
 * [왜 직접 만드는가] React Query 같은 라이브러리는 tech-stack.md에 없다. 지금 필요한 것은
 * "불러오기, 로딩, 오류, 다시 불러오기, 이전 요청 취소" 다섯 가지라 작은 훅으로 충분하다.
 *
 * [key] 요청 조건을 문자열 하나로 받는다 (검색 조건 문자열, 상품 번호 등). key가 바뀔 때만 다시 부른다.
 *       배열로 받지 않는 이유: 린트(exhaustive-deps)가 검사할 수 있게, 그리고 객체를 넣어 매번 다시 부르는 실수를 막으려고
 * [이전 요청 취소] key가 바뀌거나 화면을 떠나면 이전 요청을 AbortSignal로 취소하고 그 결과는 버린다.
 *       검색 조건을 빨리 바꿀 때 늦게 온 옛 응답이 새 결과를 덮지 않게 한다.
 * [다시 불러오는 동안 이전 data를 유지] 페이지를 넘길 때 목록이 깜빡 사라지지 않게 한다.
 *       화면은 loading으로 "불러오는 중" 표시만 덧붙인다.
 * [loading을 상태로 두지 않는다] "마지막으로 끝난 요청이 지금 요청인가"로 계산한다.
 *       효과 안에서 바로 상태를 바꾸면 화면을 한 번 더 그리게 된다 (oxlint react/set-state-in-effect)
 *
 * 사용 예:
 *   const { data, error, loading } = useApiQuery(`product-${id}`, (signal) => productApi.detail(id, signal))
 */
export interface ApiQueryState<T> {
  data: T | null
  /** 실패했으면 ApiError (화면은 error.message를 보여주고, error.code로 404 등을 가른다) */
  error: ApiError | null
  loading: boolean
  /** 같은 조건으로 다시 부른다 (오류 화면의 "다시 시도" 버튼) */
  reload: () => void
}

/** 마지막으로 끝난 요청의 결과. requestKey로 "지금 요청의 결과인지" 가른다 */
interface Settled<T> {
  requestKey: string | null
  data: T | null
  error: ApiError | null
}

export function useApiQuery<T>(key: string, load: (signal: AbortSignal) => Promise<T>): ApiQueryState<T> {
  const [reloadCount, setReloadCount] = useState(0)
  const [settled, setSettled] = useState<Settled<T>>({ requestKey: null, data: null, error: null })
  // 같은 조건이라도 "다시 시도"를 누르면 다른 요청으로 본다
  const requestKey = `${key}#${reloadCount}`

  // load는 화면이 그려질 때마다 새로 만들어진다. 요청은 key가 바뀔 때만 보내고, 그때의 최신 load를 쓴다.
  // 그리는 도중에 ref를 바꾸지 않고(React 규칙) 효과에서 바꾼다. 효과는 적힌 순서대로 돌아서 아래 요청보다 먼저 바뀐다
  const loadRef = useRef(load)
  useEffect(() => {
    loadRef.current = load
  })

  useEffect(() => {
    const controller = new AbortController()

    loadRef
      .current(controller.signal)
      .then((data) => {
        if (!controller.signal.aborted) {
          setSettled({ requestKey, data, error: null })
        }
      })
      .catch((e: unknown) => {
        if (!controller.signal.aborted) {
          const error = e instanceof ApiError ? e : new ApiError(0, 'UNKNOWN', errorMessage(e))
          // 실패해도 이전 data는 남긴다 (목록이 통째로 사라지지 않게. 오류 안내는 위에 따로 뜸)
          setSettled((previous) => ({ requestKey, data: previous.data, error }))
        }
      })

    return () => controller.abort()
  }, [requestKey])

  const reload = useCallback(() => setReloadCount((count) => count + 1), [])
  const loading = settled.requestKey !== requestKey

  return {
    data: settled.data,
    // 다시 불러오는 동안에는 이전 오류를 보여주지 않는다
    error: loading ? null : settled.error,
    loading,
    reload,
  }
}