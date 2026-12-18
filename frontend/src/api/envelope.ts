import { z } from 'zod'

/**
 * 서버 응답 형식 검사 (api.md 1.3, 1.5, #F-0 결정: zod로 실행 중에도 검사).
 *
 * [왜 실행 중에 검사하는가] TypeScript 타입은 컴파일할 때만 있다. 서버가 api.md와 다른 모양을 보내면
 * 타입은 "맞다"고 믿은 채로 화면 깊은 곳에서 undefined 오류가 난다. 받는 순간 zod로 검사해 그 자리에서 멈춘다.
 *
 * [타입을 두 번 쓰지 않는다] 모양은 zod 스키마 한 곳에만 쓰고, TypeScript 타입은 z.infer로 꺼낸다.
 *
 * 모든 API는 { success, data, error }로 감싸서 온다. 화면 코드는 이 감싼 형식을 보지 않는다:
 * src/api/의 함수가 data만 꺼내 돌려주고, 실패는 ApiError로 던진다.
 */

/** 입력값 검증 실패 때 어떤 칸이 왜 틀렸는지 (api.md 1.3) */
export const fieldErrorSchema = z.object({
  field: z.string(),
  reason: z.string(),
})
export type FieldError = z.infer<typeof fieldErrorSchema>

export const errorBodySchema = z.object({
  code: z.string(),
  message: z.string(),
  fields: z.array(fieldErrorSchema).nullable(),
})

const failureEnvelopeSchema = z.object({
  success: z.literal(false),
  data: z.null(),
  error: errorBodySchema,
})

/** 목록 응답 (api.md 1.5). page는 0부터 */
export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

/** 목록 응답 스키마. item에는 한 줄의 스키마를 넣는다 (예: pageSchema(productRowSchema)) */
export function pageSchema<T>(item: z.ZodType<T>): z.ZodType<Page<T>> {
  return z.object({
    content: z.array(item),
    page: z.number().int(),
    size: z.number().int(),
    totalElements: z.number().int(),
    totalPages: z.number().int(),
  })
}

/** 날짜·시각은 서버가 한국 시간으로 보낸다 (api.md 1.6). 시간대 표시가 없는 형식 */
export const localDateTimeSchema = z.iso.datetime({ local: true })
export const localDateSchema = z.iso.date()

/** 금액·ID (원 단위 정수. long이지만 화면에서 다루는 범위는 2^53 안) */
export const wonSchema = z.number().int()
export const idSchema = z.number().int().positive()

/**
 * 서버가 준 실패 또는 연결 실패.
 *  - status: HTTP 상태 (연결 실패면 0)
 *  - code:   서버 에러 코드 (api.md 5장). 연결 실패면 NETWORK_ERROR, 응답 모양이 틀리면 INVALID_RESPONSE
 *  - message: 화면에 그대로 보여줘도 되는 문장 (서버가 사용자용으로 만든 문장)
 */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly fields: FieldError[]

  constructor(status: number, code: string, message: string, fields: FieldError[] | null = null) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fields = fields ?? []
  }
}

/**
 * 성공 응답에서 data를 꺼낸다. 모양이 틀리면 ApiError(INVALID_RESPONSE).
 * data가 없는 API(로그아웃 등)는 schema에 z.null()을 넣는다
 */
export function parseData<T>(body: unknown, schema: z.ZodType<T>, status: number): T {
  const result = z.object({ success: z.literal(true), data: schema, error: z.null() }).safeParse(body)
  if (result.success) {
    return result.data.data
  }
  reportInvalidResponse(result.error)
  throw new ApiError(status, 'INVALID_RESPONSE', '서버 응답 형식이 예상과 다릅니다. 잠시 뒤 다시 시도해 주세요')
}

/** 실패 응답 본문이면 ApiError, 아니면 null (프록시 오류 화면 같은 다른 형식) */
export function parseFailure(body: unknown, status: number): ApiError | null {
  const result = failureEnvelopeSchema.safeParse(body)
  if (!result.success) {
    return null
  }
  const { code, message, fields } = result.data.error
  return new ApiError(status, code, message, fields)
}

/**
 * 어떤 칸이 어떻게 틀렸는지만 콘솔에 남긴다. **값은 남기지 않는다** (토큰·개인정보가 섞일 수 있음, conventions.md 10장)
 */
function reportInvalidResponse(error: z.ZodError): void {
  const issues = error.issues.map((issue) => `${issue.path.join('.') || '(전체)'}: ${issue.code}`)
  console.error('[API] 응답 형식이 api.md와 다릅니다', issues)
}

/** 화면에 띄울 한 문장. 모르는 예외는 내부 내용을 보여주지 않는다 */
export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }
  return '알 수 없는 오류가 났습니다. 잠시 뒤 다시 시도해 주세요'
}