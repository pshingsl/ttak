import { beforeEach, describe, expect, it, vi } from 'vitest'
import { authApi } from '../api/auth'
import { ApiError } from '../api/envelope'
import { useAuthStore } from '../stores/authStore'
import { signupAndLogin } from './session'

/**
 * 가입 후 자동 로그인 (F-1-2 결정). 서버 대신 authApi를 가짜로 바꿔 세 경우를 확인한다.
 * 값은 모두 가짜 (conventions.md 16장)
 */
vi.mock('../api/auth', () => ({
  authApi: {
    signup: vi.fn(),
    login: vi.fn(),
    me: vi.fn(),
    logout: vi.fn(),
    adminLogin: vi.fn(),
    loginIdExists: vi.fn(),
  },
}))

const request = { loginId: 'testuser01', password: 'Test1234!', nickname: '테스트회원' }
const token = { accessToken: 'fake-access', expiresIn: 1800, member: { memberId: 2, nickname: '테스트회원' } }
const me = { memberId: 2, loginId: 'testuser01', nickname: '테스트회원', isSeller: false, sellerStatus: null }

describe('signupAndLogin', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    useAuthStore.getState().clear()
  })

  it('가입·로그인 모두 성공하면 LOGGED_IN, 로그인 상태가 된다', async () => {
    vi.mocked(authApi.signup).mockResolvedValue({ memberId: 2 })
    vi.mocked(authApi.login).mockResolvedValue(token)
    vi.mocked(authApi.me).mockResolvedValue(me)

    await expect(signupAndLogin(request)).resolves.toBe('LOGGED_IN')

    expect(authApi.login).toHaveBeenCalledWith({ loginId: 'testuser01', password: 'Test1234!' })
    expect(useAuthStore.getState().session?.kind).toBe('MEMBER')
  })

  it('가입은 됐는데 로그인이 실패하면(요청 제한 등) 오류를 던지지 않고 SIGNED_UP_ONLY', async () => {
    vi.mocked(authApi.signup).mockResolvedValue({ memberId: 2 })
    vi.mocked(authApi.login).mockRejectedValue(new ApiError(429, 'TOO_MANY_REQUESTS', '요청이 너무 많습니다'))

    await expect(signupAndLogin(request)).resolves.toBe('SIGNED_UP_ONLY')

    expect(useAuthStore.getState().session).toBeNull()
  })

  it('로그인은 됐고 내 정보만 실패하면 LOGGED_IN (판매자 메뉴만 늦게 뜸)', async () => {
    vi.mocked(authApi.signup).mockResolvedValue({ memberId: 2 })
    vi.mocked(authApi.login).mockResolvedValue(token)
    vi.mocked(authApi.me).mockRejectedValue(new ApiError(0, 'NETWORK_ERROR', '연결 실패'))

    await expect(signupAndLogin(request)).resolves.toBe('LOGGED_IN')
  })

  it('가입이 실패하면(아이디 중복) 그대로 던지고 로그인은 부르지 않는다', async () => {
    vi.mocked(authApi.signup).mockRejectedValue(new ApiError(409, 'LOGIN_ID_DUPLICATED', '이미 사용 중인 아이디입니다'))

    await expect(signupAndLogin(request)).rejects.toMatchObject({ code: 'LOGIN_ID_DUPLICATED' })

    expect(authApi.login).not.toHaveBeenCalled()
  })
})