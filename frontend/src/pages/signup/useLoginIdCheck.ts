import { useCallback, useEffect, useRef, useState } from 'react'
import { authApi } from '../../api/auth'
import { checkLoginId } from './signupRules'

/**
 * 아이디 중복 확인 (api.md 4.1-2, F-1-2 결정: 입력칸을 떠날 때 자동으로).
 *
 *  - 형식(영문 소문자·숫자 4~20자)이 맞을 때만 서버에 묻는다. 틀린 형식은 서버가 400을 주고, 요청 수만 쓴다
 *  - 같은 아이디를 이미 확인했으면 다시 묻지 않는다 (인증 API는 IP별 1분 20회 제한, S-02)
 *  - 결과에는 "어느 아이디의 결과인지"를 같이 둔다. 확인 중에 아이디를 고치면 옛 결과를 새 아이디에 붙이지 않는다
 *  - 새로 확인하면 이전 요청은 취소한다
 *  - 확인이 실패해도(요청 제한 429, 서버 오류) 가입은 막지 않는다. 마지막 판단은 가입 API가 한다 (LOGIN_ID_DUPLICATED)
 */
export type LoginIdStatus = 'checking' | 'available' | 'taken' | 'unknown'

interface CheckResult {
  loginId: string
  status: LoginIdStatus
}

export function useLoginIdCheck() {
  const [result, setResult] = useState<CheckResult | null>(null)
  const controllerRef = useRef<AbortController | null>(null)

  // 화면을 떠나면 진행 중인 확인을 취소한다
  useEffect(() => () => controllerRef.current?.abort(), [])

  const check = useCallback(
    (loginId: string) => {
      if (checkLoginId(loginId) !== null) {
        return // 형식이 틀리면 묻지 않는다 (형식 오류는 화면 규칙이 보여줌)
      }
      if (result?.loginId === loginId && result.status !== 'unknown') {
        return // 이미 확인한 아이디 (실패했던 것만 다시 묻는다)
      }
      controllerRef.current?.abort()
      const controller = new AbortController()
      controllerRef.current = controller
      setResult({ loginId, status: 'checking' })

      authApi
        .loginIdExists(loginId, controller.signal)
        .then(({ exists }) => {
          if (!controller.signal.aborted) {
            setResult({ loginId, status: exists ? 'taken' : 'available' })
          }
        })
        .catch(() => {
          if (!controller.signal.aborted) {
            setResult({ loginId, status: 'unknown' })
          }
        })
    },
    [result],
  )

  /** 가입 API가 LOGIN_ID_DUPLICATED를 주면(확인 뒤 다른 사람이 먼저 가입) 그 아이디를 "사용 중"으로 표시 */
  const markTaken = useCallback((loginId: string) => setResult({ loginId, status: 'taken' }), [])

  /** 지금 입력한 아이디의 확인 결과. 다른 아이디의 결과면 null (아직 확인 안 함) */
  const statusOf = useCallback(
    (loginId: string): LoginIdStatus | null => (result?.loginId === loginId ? result.status : null),
    [result],
  )

  return { check, markTaken, statusOf }
}