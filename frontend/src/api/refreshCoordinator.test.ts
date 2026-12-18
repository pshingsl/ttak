import { describe, expect, it, vi } from 'vitest'
import { createRefreshCoordinator } from './refreshCoordinator'

const noSleep = () => Promise.resolve()

describe('createRefreshCoordinator (api.md 4.2, S-06)', () => {
  it('동시에 세 번 불러도 재발급은 한 번만 보내고, 셋 다 같은 결과를 받는다', async () => {
    let resolve!: (token: string) => void
    const refreshOnce = vi.fn(() => new Promise<string | null>((r) => (resolve = r)))
    const coordinator = createRefreshCoordinator(refreshOnce, { sleep: noSleep })

    const results = Promise.all([coordinator.refresh(), coordinator.refresh(), coordinator.refresh()])
    resolve('new-token')

    expect(await results).toEqual(['new-token', 'new-token', 'new-token'])
    expect(refreshOnce).toHaveBeenCalledTimes(1)
  })

  it('첫 시도가 401이면 0.5초 기다렸다가 딱 한 번 더 시도한다 (다른 탭이 먼저 재발급한 경우)', async () => {
    const refreshOnce = vi.fn<() => Promise<string | null>>()
      .mockResolvedValueOnce(null)
      .mockResolvedValueOnce('from-other-tab-cookie')
    const sleep = vi.fn(noSleep)
    const coordinator = createRefreshCoordinator(refreshOnce, { sleep })

    expect(await coordinator.refresh()).toBe('from-other-tab-cookie')
    expect(sleep).toHaveBeenCalledWith(500)
    expect(refreshOnce).toHaveBeenCalledTimes(2)
  })

  it('두 번 다 401이면 null (로그인 화면으로). 세 번째는 보내지 않는다', async () => {
    const refreshOnce = vi.fn<() => Promise<string | null>>().mockResolvedValue(null)
    const coordinator = createRefreshCoordinator(refreshOnce, { sleep: noSleep })

    expect(await coordinator.refresh()).toBeNull()
    expect(refreshOnce).toHaveBeenCalledTimes(2)
  })

  it('끝난 뒤 다시 부르면 새로 재발급한다 (30분 뒤 다음 만료)', async () => {
    const refreshOnce = vi.fn<() => Promise<string | null>>()
      .mockResolvedValueOnce('first')
      .mockResolvedValueOnce('second')
    const coordinator = createRefreshCoordinator(refreshOnce, { sleep: noSleep })

    expect(await coordinator.refresh()).toBe('first')
    expect(await coordinator.refresh()).toBe('second')
  })

  it('401이 아닌 오류(서버 다운)는 다시 시도하지 않고 그대로 던진다. 끝나면 다음 호출은 새로 시작', async () => {
    const refreshOnce = vi.fn<() => Promise<string | null>>()
      .mockRejectedValueOnce(new Error('network'))
      .mockResolvedValueOnce('ok')
    const coordinator = createRefreshCoordinator(refreshOnce, { sleep: noSleep })

    await expect(coordinator.refresh()).rejects.toThrow('network')
    expect(await coordinator.refresh()).toBe('ok')
  })
})