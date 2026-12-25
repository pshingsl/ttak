// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../../api/envelope'
import { sellerSettlementApi, type Settlement, type SettlementSummary } from '../../../api/sellerSettlements'
import SellerSettlementPage from './SellerSettlementPage'

/**
 * 정산 화면(요약 + 내역) 테스트 (F-2-4). 서버는 가짜로 바꾼다. 값은 모두 가짜 (conventions.md 16장).
 * 오늘은 2026-12-25로 고정한다 (빠른 선택 기간 계산을 확인하려고).
 * 확인하는 것: 요약 값·미수금 안내, 기간 빠른 선택·직접 날짜가 주소창과 API 인자([from, to))에 맞음, 상태 거르기,
 *             서버가 기간을 거절하면 그 이유를 보여 줌, 내역 줄은 상세로 가는 링크
 */
vi.mock('../../../api/sellerSettlements', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../../api/sellerSettlements')>()
  return { ...actual, sellerSettlementApi: { summary: vi.fn(), list: vi.fn() } } // 상태 스키마는 진짜를 쓴다
})

const summary = vi.mocked(sellerSettlementApi.summary)
const list = vi.mocked(sellerSettlementApi.list)

function summaryOf(overrides: Partial<SettlementSummary> = {}): SettlementSummary {
  return {
    pendingBalance: 125000,
    outstandingAmount: 0,
    nextPayoutDate: '2026-12-29',
    lastSettlement: { settlementId: 300, periodStart: '2026-12-14T00:00:00', payoutAmount: 89000, status: 'PAID' },
    ...overrides,
  }
}

function settlement(settlementId: number, overrides: Partial<Settlement> = {}): Settlement {
  return {
    settlementId,
    periodStart: '2026-12-14T00:00:00',
    periodEnd: '2026-12-21T00:00:00',
    totalSaleAmount: 100000,
    totalFeeAmount: 11000,
    totalFeeVatAmount: 0,
    totalAdjustmentAmount: 0,
    carryOverAmount: 0,
    payoutAmount: 89000,
    payoutDate: '2026-12-23',
    status: 'PAID',
    ...overrides,
  }
}

function page(content: Settlement[]) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages: 1 }
}

function WhereAmI() {
  const location = useLocation()
  return <div data-testid="where">{`${location.pathname}${location.search}`}</div>
}

function renderAt(path = '/seller/settlements') {
  render(
    <StrictMode>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route
            path="/seller/settlements"
            element={
              <>
                <SellerSettlementPage />
                <WhereAmI />
              </>
            }
          />
        </Routes>
      </MemoryRouter>
    </StrictMode>,
  )
}

function where() {
  return screen.getByTestId('where').textContent
}

function lastSearch() {
  return list.mock.lastCall?.[0]
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-12-25T12:00:00'))
  summary.mockResolvedValue(summaryOf())
  list.mockResolvedValue(page([settlement(300)]))
})
afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.resetAllMocks()
})

describe('SellerSettlementPage', () => {
  it('요약: 정산 예정 잔액·다음 지급일·지난 정산(상세 링크). 미수금이 없으면 안내 없음', async () => {
    renderAt()
    expect(await screen.findByText('125,000원')).toBeTruthy()
    expect(screen.getByText('2026-12-29 (화)')).toBeTruthy()
    expect(screen.getByRole('link', { name: '89,000원' }).getAttribute('href')).toBe('/seller/settlements/300')
    expect(screen.queryByText(/미수금/)).toBeNull()
  })

  it('미수금이 있으면 따로 알린다', async () => {
    summary.mockResolvedValue(summaryOf({ pendingBalance: 0, outstandingAmount: 3000, nextPayoutDate: null, lastSettlement: null }))
    renderAt()
    expect(await screen.findByText('미수금 3,000원이 있습니다. 앞으로 생기는 판매 대금에서 먼저 차감됩니다.')).toBeTruthy()
  })

  it('처음엔 전체 기간·전체 상태. 내역 줄은 기간(끝은 하루 전)·지급 금액·지급일, 상세로 가는 링크', async () => {
    renderAt()
    const row = (await screen.findByText('2026-12-14 ~ 2026-12-20')).closest('a')
    if (!row) throw new Error('내역 줄이 없습니다')
    expect(row.getAttribute('href')).toBe('/seller/settlements/300')
    expect(within(row).getByText('2026-12-23 (수) 지급')).toBeTruthy()
    expect(lastSearch()).toEqual({ from: null, to: null, status: null, page: 0, size: 20 })
  })

  it('최근 3개월: 주소창 range=3m, API는 [3개월 전, 내일)', async () => {
    renderAt()
    await screen.findByText('2026-12-14 ~ 2026-12-20')
    fireEvent.click(screen.getByRole('button', { name: '최근 3개월' }))

    await waitFor(() => expect(where()).toBe('/seller/settlements?range=3m'))
    await waitFor(() => expect(lastSearch()).toMatchObject({ from: '2026-09-25', to: '2026-12-26' }))
  })

  it('직접 날짜: 끝 날짜는 포함으로 보이고 보낼 때 하루 더한다. 앞뒤가 바뀌면 화면에서 막는다', async () => {
    renderAt()
    await screen.findByText('2026-12-14 ~ 2026-12-20')
    const form = screen.getByRole('form', { name: '정산 기간 직접 고르기' })
    const from = form.querySelector<HTMLInputElement>('input[name="from"]')
    const to = form.querySelector<HTMLInputElement>('input[name="to"]')
    if (!from || !to) throw new Error('날짜 칸이 없습니다')

    fireEvent.change(from, { target: { value: '2026-11-30' } })
    fireEvent.change(to, { target: { value: '2026-11-01' } })
    fireEvent.click(within(form).getByRole('button', { name: '조회' }))
    expect(await screen.findByText('끝 날짜가 시작 날짜보다 앞입니다')).toBeTruthy()
    expect(where()).toBe('/seller/settlements')

    fireEvent.change(from, { target: { value: '2026-11-01' } })
    fireEvent.change(to, { target: { value: '2026-11-30' } })
    fireEvent.click(within(form).getByRole('button', { name: '조회' }))
    await waitFor(() => expect(where()).toBe('/seller/settlements?from=2026-11-01&to=2026-11-30'))
    await waitFor(() => expect(lastSearch()).toMatchObject({ from: '2026-11-01', to: '2026-12-01' }))
  })

  it('상태 거르기: 주소창 status=PAID, API에도. 기간은 그대로 둔다', async () => {
    renderAt('/seller/settlements?range=1m')
    await screen.findByText('2026-12-14 ~ 2026-12-20')
    fireEvent.click(within(screen.getByRole('group', { name: '정산 상태 거르기' })).getByRole('button', { name: '지급 완료' }))

    await waitFor(() => expect(where()).toBe('/seller/settlements?range=1m&status=PAID'))
    await waitFor(() => expect(lastSearch()).toMatchObject({ from: '2026-11-25', to: '2026-12-26', status: 'PAID' }))
  })

  it('서버가 기간을 거절하면(400 INVALID_INPUT) 그 이유를 보여 준다 (최대 기간 숫자는 화면에 없음)', async () => {
    list.mockRejectedValue(
      new ApiError(400, 'INVALID_INPUT', '입력값이 올바르지 않습니다', [{ field: 'to', reason: '조회 기간은 최대 1년입니다' }]),
    )
    renderAt('/seller/settlements?from=2024-01-01&to=2026-12-01')
    expect(await screen.findByText('조회 조건을 확인해 주세요: 조회 기간은 최대 1년입니다')).toBeTruthy()
  })

  it('정산이 하나도 없으면 매주 정산된다는 안내', async () => {
    list.mockResolvedValue(page([]))
    renderAt()
    expect(await screen.findByText('아직 정산이 없습니다. 구매 확정된 주문은 매주 정산됩니다.')).toBeTruthy()
  })
})