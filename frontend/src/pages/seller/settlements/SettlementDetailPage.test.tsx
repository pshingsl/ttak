// @vitest-environment jsdom
import { cleanup, render, screen, within } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../../api/envelope'
import { sellerSettlementApi, type SettlementDetail } from '../../../api/sellerSettlements'
import SettlementDetailPage from './SettlementDetailPage'

/**
 * 정산 상세 테스트 (F-2-4). 서버는 가짜로 바꾼다. 값은 모두 가짜 (conventions.md 16장).
 * 확인하는 것: 금액은 서버 값 그대로(화면에서 계산하지 않음), 0원인 줄은 감춤, 요율 %, 넓은 화면은 표·휴대폰은 카드, 404
 */
vi.mock('../../../api/sellerSettlements', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../../api/sellerSettlements')>()
  return { ...actual, sellerSettlementApi: { detail: vi.fn() } }
})

const detail = vi.mocked(sellerSettlementApi.detail)

function settlement(overrides: Partial<SettlementDetail> = {}): SettlementDetail {
  return {
    settlementId: 300,
    periodStart: '2026-12-14T00:00:00',
    periodEnd: '2026-12-21T00:00:00',
    totalSaleAmount: 33000,
    totalFeeAmount: 3600,
    totalFeeVatAmount: 0,
    totalAdjustmentAmount: 0,
    carryOverAmount: 0,
    // 일부러 판매 - 수수료(29,400)와 다른 값: 화면이 계산하지 않고 서버 값을 그대로 쓰는지 본다
    payoutAmount: 29_399,
    payoutDate: '2026-12-23',
    status: 'CONFIRMED',
    items: [
      {
        settlementItemId: 5001,
        itemType: 'SALE',
        productName: '테스트 지갑',
        saleAmount: 30000,
        feeRateBps: 1200,
        feeAmount: 3600,
        feeVatAmount: 0,
        settleAmount: 26400,
        confirmedAt: '2026-12-15T10:00:00',
      },
      {
        settlementItemId: 5002,
        itemType: 'SHIPPING_FEE',
        productName: null,
        saleAmount: 3000,
        feeRateBps: null,
        feeAmount: 0,
        feeVatAmount: 0,
        settleAmount: 3000,
        confirmedAt: '2026-12-15T10:00:00',
      },
    ],
    ...overrides,
  }
}

function renderAt(path = '/seller/settlements/300') {
  render(
    <StrictMode>
      <MemoryRouter initialEntries={[path]}>
        <Routes>
          <Route path="/seller/settlements/:settlementId" element={<SettlementDetailPage />} />
        </Routes>
      </MemoryRouter>
    </StrictMode>,
  )
}

/** 휴대폰 폭인 것처럼 (MUI useMediaQuery는 matchMedia를 본다. jsdom에는 없어서 기본은 넓은 화면) */
function pretendNarrow() {
  window.matchMedia = vi.fn().mockImplementation((query: string) => ({
    matches: query.includes('max-width'),
    media: query,
    onchange: null,
    addListener: vi.fn(),
    removeListener: vi.fn(),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    dispatchEvent: vi.fn(),
  }))
}

afterEach(() => {
  cleanup()
  vi.resetAllMocks()
  // @ts-expect-error 테스트에서 넣은 가짜 matchMedia를 지운다 (jsdom 기본으로 돌림)
  delete window.matchMedia
})

describe('SettlementDetailPage', () => {
  it('기간·상태·지급일. 금액 내역은 서버 값 그대로(지급 금액을 계산하지 않음), 0원인 부가세·조정·이월 줄은 감춘다', async () => {
    detail.mockResolvedValue(settlement())
    renderAt()

    expect(await screen.findByText('2026-12-14 ~ 2026-12-20 정산')).toBeTruthy()
    expect(screen.getByText('지급 대기')).toBeTruthy()
    expect(screen.getByText(/지급일: 2026-12-23 \(수\)/)).toBeTruthy()
    expect(screen.getByText('33,000원')).toBeTruthy()
    expect(screen.getByText('− 3,600원')).toBeTruthy()
    expect(screen.getByLabelText('지급 금액').textContent).toBe('29,399원')
    expect(screen.queryByText('수수료 부가세')).toBeNull()
    expect(screen.queryByText('조정')).toBeNull()
  })

  it('넓은 화면은 표: 항목 종류·상품·요율(%)·정산 금액. 배송비 줄은 상품·요율이 "-"', async () => {
    detail.mockResolvedValue(settlement())
    renderAt()

    const table = await screen.findByRole('table', { name: '정산 항목' })
    const rows = within(table).getAllByRole('row')
    expect(rows).toHaveLength(3) // 머리 + 항목 2
    expect(within(rows[1]).getByText('판매')).toBeTruthy()
    expect(within(rows[1]).getByText('12%')).toBeTruthy()
    expect(within(rows[1]).getByText('26,400원')).toBeTruthy()
    expect(within(rows[2]).getByText('배송비')).toBeTruthy()
    expect(within(rows[2]).getAllByText('-')).toHaveLength(2)
  })

  it('휴대폰 폭이면 표 대신 항목마다 카드', async () => {
    pretendNarrow()
    detail.mockResolvedValue(settlement())
    renderAt()

    expect(await screen.findByText('판매 · 테스트 지갑')).toBeTruthy()
    expect(screen.queryByRole('table')).toBeNull()
    expect(screen.getByText('요율 12%')).toBeTruthy()
  })

  it('조정·이월이 있으면 그 줄도 보인다', async () => {
    detail.mockResolvedValue(settlement({ totalAdjustmentAmount: 5000, carryOverAmount: -2000, status: 'PENDING', payoutDate: null }))
    renderAt()
    expect(await screen.findByText('조정')).toBeTruthy()
    expect(screen.getByText('+ 5,000원')).toBeTruthy()
    expect(screen.getByText('지난 정산 이월')).toBeTruthy()
    expect(screen.queryByText(/지급일:/)).toBeNull()
  })

  it('없거나 남의 정산(404)이면 "찾을 수 없음", 숫자가 아닌 주소는 서버에 묻지 않는다', async () => {
    detail.mockRejectedValue(new ApiError(404, 'SETTLEMENT_NOT_FOUND', '정산을 찾을 수 없습니다'))
    renderAt()
    expect(await screen.findByText('정산을 찾을 수 없습니다')).toBeTruthy()

    cleanup()
    detail.mockClear()
    renderAt('/seller/settlements/abc')
    expect(await screen.findByText('정산을 찾을 수 없습니다')).toBeTruthy()
    expect(detail).not.toHaveBeenCalled()
  })
})