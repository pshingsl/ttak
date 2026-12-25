// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../../api/envelope'
import { sellerApplicationApi, type MySellerApplication } from '../../../api/sellerApplication'
import { loadMe } from '../../../auth/session'
import SellerApplyPage from './SellerApplyPage'

/**
 * 판매자 신청 화면 테스트 (F-2-1). 서버는 가짜로 바꾼다. 값은 모두 가짜 (conventions.md 16장).
 * 확인하는 것: 상태별 화면(신청 전·승인 대기·반려), 화면 검사, 보내는 값(숫자만), 서버 칸 오류, 두 번 눌러도 한 번
 */
vi.mock('../../../api/sellerApplication', () => ({ sellerApplicationApi: { apply: vi.fn(), mine: vi.fn() } }))
vi.mock('../../../auth/session', () => ({ loadMe: vi.fn() }))

const mine = vi.mocked(sellerApplicationApi.mine)
const apply = vi.mocked(sellerApplicationApi.apply)

const NOT_FOUND = new ApiError(404, 'SELLER_NOT_FOUND', '판매자 정보를 찾을 수 없습니다')

/**
 * 신청을 보내기 전에는 404, 보낸 뒤에는 승인 대기. StrictMode에서 처음 조회가 두 번 나가도 같은 답을 주려고
 * "한 번만 404"(mockRejectedValueOnce) 대신 신청 여부로 답을 정한다
 */
function notAppliedUntilApply() {
  mine.mockImplementation(() => (apply.mock.calls.length > 0 ? Promise.resolve(application()) : Promise.reject(NOT_FOUND)))
}

function application(overrides: Partial<MySellerApplication> = {}): MySellerApplication {
  return {
    sellerId: 10,
    status: 'PENDING',
    businessNumber: '0000000000',
    businessName: '테스트공방',
    bankCode: '004',
    accountNumberMasked: '000-***-***123',
    accountHolder: '홍길동',
    rejectReason: null,
    ...overrides,
  }
}

function renderPage() {
  render(
    <StrictMode>
      <MemoryRouter>
        <SellerApplyPage />
      </MemoryRouter>
    </StrictMode>,
  )
}

function input(name: string): HTMLInputElement {
  const element = document.querySelector<HTMLInputElement>(`input[name="${name}"]`)
  if (!element) {
    throw new Error(`${name} 칸이 없습니다`)
  }
  return element
}

/** MUI 고르기 칸: 눌러서 목록을 열고 은행을 고른다 */
function chooseBank(name: string) {
  fireEvent.mouseDown(screen.getByRole('combobox', { name: /은행/ }))
  fireEvent.click(within(screen.getByRole('listbox')).getByRole('option', { name }))
}

function fillValid() {
  fireEvent.change(input('businessNumber'), { target: { value: '0000000000' } })
  fireEvent.change(input('businessName'), { target: { value: ' 테스트공방 ' } })
  chooseBank('KB국민은행')
  fireEvent.change(input('accountNumber'), { target: { value: '000-0000-0000-123' } })
  fireEvent.change(input('accountHolder'), { target: { value: '홍길동' } })
}

beforeEach(() => {
  vi.mocked(loadMe).mockResolvedValue(undefined)
})
afterEach(() => {
  cleanup()
  vi.resetAllMocks()
})

describe('SellerApplyPage', () => {
  it('신청한 적 없으면 빈 양식. 빈 채로 누르면 칸 오류만, 서버에 보내지 않는다', async () => {
    mine.mockRejectedValue(NOT_FOUND)
    renderPage()

    fireEvent.click(await screen.findByRole('button', { name: '판매자 신청' }))
    expect(await screen.findByText('사업자등록번호 10자리를 입력해 주세요')).toBeTruthy()
    expect(screen.getByText('은행을 골라 주세요')).toBeTruthy()
    expect(apply).not.toHaveBeenCalled()
  })

  it('사업자번호는 자동 하이픈, 계좌번호는 숫자만. 보낼 때는 숫자만 보내고 내 정보를 다시 받는다', async () => {
    notAppliedUntilApply()
    apply.mockResolvedValue({ sellerId: 10, status: 'PENDING', accountNumberMasked: '000-***-***123' })
    renderPage()
    await screen.findByRole('button', { name: '판매자 신청' })

    fillValid()
    expect(input('businessNumber').value).toBe('000-00-00000')
    expect(input('accountNumber').value).toBe('00000000000123')
    fireEvent.click(screen.getByRole('button', { name: '판매자 신청' }))

    expect(await screen.findByText(/판매자 신청을 검토하고 있습니다/)).toBeTruthy()
    expect(apply).toHaveBeenCalledWith({
      businessNumber: '0000000000',
      businessName: '테스트공방',
      account: { bankCode: '004', accountNumber: '00000000000123', accountHolder: '홍길동' },
    })
    expect(loadMe).toHaveBeenCalledTimes(1)
    expect(screen.getByText('KB국민은행 000-***-***123')).toBeTruthy() // 승인 대기 화면은 가린 계좌번호만
  })

  it('반려됐으면 사유와 이전 내용으로 채운 양식. 계좌번호는 비어 있다', async () => {
    mine.mockResolvedValue(application({ status: 'REJECTED', rejectReason: '사업자번호와 상호가 일치하지 않음' }))
    renderPage()

    expect(await screen.findByText('사유: 사업자번호와 상호가 일치하지 않음')).toBeTruthy()
    expect(input('businessNumber').value).toBe('000-00-00000')
    expect(input('businessName').value).toBe('테스트공방')
    expect(input('bankCode').value).toBe('004')
    expect(input('accountNumber').value).toBe('')
    expect(input('accountHolder').value).toBe('홍길동')
  })

  it('다른 판매자가 쓰는 사업자번호(409)와 서버 칸 오류(account.accountNumber)는 그 칸에 보인다', async () => {
    mine.mockResolvedValue(application({ status: 'REJECTED' }))
    apply.mockRejectedValueOnce(new ApiError(409, 'BUSINESS_NUMBER_DUPLICATED', '이미 등록된 사업자번호입니다'))
    renderPage()
    await screen.findByRole('button', { name: '판매자 신청' })
    fireEvent.change(input('accountNumber'), { target: { value: '0000000000123' } })

    fireEvent.click(screen.getByRole('button', { name: '판매자 신청' }))
    expect(await screen.findByText('이미 다른 판매자가 쓰고 있는 사업자등록번호입니다')).toBeTruthy()

    apply.mockRejectedValueOnce(
      new ApiError(400, 'INVALID_INPUT', '입력값이 올바르지 않습니다', [{ field: 'account.accountNumber', reason: '숫자 10~16자리여야 합니다' }]),
    )
    fireEvent.click(screen.getByRole('button', { name: '판매자 신청' }))
    expect(await screen.findByText('숫자 10~16자리여야 합니다')).toBeTruthy()
  })

  it('신청을 두 번 빠르게 눌러도 요청은 하나', async () => {
    notAppliedUntilApply()
    let resolve: (value: { sellerId: number; status: 'PENDING'; accountNumberMasked: string }) => void = () => {}
    apply.mockReturnValue(new Promise((r) => (resolve = r)))
    renderPage()
    await screen.findByRole('button', { name: '판매자 신청' })
    fillValid()

    const button = screen.getByRole('button', { name: '판매자 신청' })
    act(() => {
      fireEvent.click(button)
      fireEvent.click(button) // 같은 그리기 안에서 두 번 (disabled가 아직 안 바뀜)
    })
    expect(apply).toHaveBeenCalledTimes(1)

    await act(async () => {
      resolve({ sellerId: 10, status: 'PENDING', accountNumberMasked: '000-***-***123' })
      await Promise.resolve()
    })
    expect(await screen.findByText(/판매자 신청을 검토하고 있습니다/)).toBeTruthy()
  })

  it('승인된 판매자면 판매자 센터로 가는 버튼', async () => {
    mine.mockResolvedValue(application({ status: 'APPROVED' }))
    renderPage()
    expect((await screen.findByRole('link', { name: '판매자 센터로' })).getAttribute('href')).toBe('/seller')
  })
})