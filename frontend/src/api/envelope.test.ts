import { afterEach, describe, expect, it, vi } from 'vitest'
import { z } from 'zod'
import { ApiError, pageSchema, parseData, parseFailure } from './envelope'

const itemSchema = z.object({ productId: z.number().int(), name: z.string() })

describe('parseData (api.md 1.3, 응답을 실행 중에도 검사)', () => {
  afterEach(() => vi.restoreAllMocks())

  it('모양이 맞으면 data만 꺼낸다. api.md에 없는 칸은 버린다', () => {
    const body = { success: true, data: { productId: 1, name: '데모 머그컵', extra: 'x' }, error: null }

    expect(parseData(body, itemSchema, 200)).toEqual({ productId: 1, name: '데모 머그컵' })
  })

  it('칸이 빠졌거나 타입이 다르면 INVALID_RESPONSE. 콘솔에는 칸 이름만 남고 값은 남지 않는다', () => {
    const console = vi.spyOn(globalThis.console, 'error').mockImplementation(() => undefined)
    const body = { success: true, data: { productId: 'secret-value' }, error: null }

    expect(() => parseData(body, itemSchema, 200)).toThrow(ApiError)
    try {
      parseData(body, itemSchema, 200)
    } catch (e) {
      expect(e).toBeInstanceOf(ApiError)
      expect(e instanceof ApiError && e.code).toBe('INVALID_RESPONSE')
    }
    expect(JSON.stringify(console.mock.calls)).toContain('data.productId')
    expect(JSON.stringify(console.mock.calls)).not.toContain('secret-value')
  })

  it('data가 없는 API는 z.null()로 받는다 (로그아웃)', () => {
    expect(parseData({ success: true, data: null, error: null }, z.null(), 200)).toBeNull()
  })

  it('목록 응답 (api.md 1.5)', () => {
    const body = {
      success: true,
      data: { content: [{ productId: 1, name: 'a' }], page: 0, size: 20, totalElements: 1, totalPages: 1 },
      error: null,
    }

    expect(parseData(body, pageSchema(itemSchema), 200).content[0]?.name).toBe('a')
  })
})

describe('parseFailure', () => {
  it('서버 실패 본문이면 code·message·fields를 가진 ApiError', () => {
    const body = {
      success: false,
      data: null,
      error: { code: 'INVALID_INPUT', message: '입력값이 올바르지 않습니다', fields: [{ field: 'price', reason: '0보다 커야 합니다' }] },
    }

    const error = parseFailure(body, 400)

    expect(error?.code).toBe('INVALID_INPUT')
    expect(error?.status).toBe(400)
    expect(error?.fields).toEqual([{ field: 'price', reason: '0보다 커야 합니다' }])
  })

  it('다른 형식(프록시 오류 HTML 등)이면 null', () => {
    expect(parseFailure('<html>502 Bad Gateway</html>', 502)).toBeNull()
  })
})