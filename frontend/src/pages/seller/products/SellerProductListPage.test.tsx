// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../../api/envelope'
import { productApi } from '../../../api/products'
import { sellerProductApi, type SellerProduct } from '../../../api/sellerProducts.ts'
import SellerProductListPage from './SellerProductListPage'

/**
 * 내 상품 관리 화면 테스트 (F-2-2). 서버는 가짜로 바꾼다. 값은 모두 가짜 (conventions.md 16장).
 * 확인하는 것: 거르기·쪽이 주소창과 API 인자에 맞음, 판매 중지는 바로(두 번 눌러도 한 번), 데모 상품 안내,
 *             삭제는 확인 창 뒤에만, 수정 창은 그 줄 값으로 채우고 숫자로 보냄, 등록 화면이 넘긴 알림
 */
vi.mock('../../../api/sellerProducts', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../../api/sellerProducts.ts')>()
  return {
    ...actual, // sellerProductStatusSchema는 진짜를 쓴다
    sellerProductApi: { list: vi.fn(), changeStatus: vi.fn(), remove: vi.fn(), update: vi.fn() },
  }
})
vi.mock('../../../api/products', () => ({ productApi: { categories: vi.fn() } }))

const list = vi.mocked(sellerProductApi.list)

function product(productId: number, overrides: Partial<SellerProduct> = {}): SellerProduct {
  return {
    productId,
    name: `테스트 상품 ${productId}`,
    categoryId: 1,
    categoryName: '의류',
    price: 30000,
    shippingFee: 3000,
    status: 'ON_SALE',
    mainImageUrl: null,
    createdAt: '2026-12-08T10:00:00',
    ...overrides,
  }
}

function page(content: SellerProduct[], totalPages = 1) {
  return { content, page: 0, size: 20, totalElements: content.length, totalPages }
}

/** 지금 주소를 화면에 적어 둔다 (거르기가 주소창을 바꾸는지 보려고) */
function WhereAmI() {
  const location = useLocation()
  return <div data-testid="where">{`${location.pathname}${location.search}`}</div>
}

function renderAt(path = '/seller/products', state?: unknown) {
  render(
    <StrictMode>
      <MemoryRouter initialEntries={[{ pathname: path.split('?')[0], search: path.includes('?') ? `?${path.split('?')[1]}` : '', state }]}>
        <Routes>
          <Route
            path="/seller/products"
            element={
              <>
                <SellerProductListPage />
                <WhereAmI />
              </>
            }
          />
        </Routes>
      </MemoryRouter>
    </StrictMode>,
  )
}

beforeEach(() => {
  vi.mocked(productApi.categories).mockResolvedValue([
    { categoryId: 1, code: 'CLOTHING', name: '의류' },
    { categoryId: 2, code: 'GOODS', name: '잡화' },
  ])
})
afterEach(() => {
  cleanup()
  vi.resetAllMocks()
})

describe('SellerProductListPage', () => {
  it('상품 줄마다 상태·카테고리·가격. 거르기를 누르면 주소창과 API 인자가 바뀐다', async () => {
    list.mockResolvedValue(page([product(101), product(102, { status: 'STOPPED', shippingFee: 0 })]))
    renderAt('/seller/products?page=2')

    const row = (await screen.findByText('테스트 상품 101')).closest('li')
    if (!row) throw new Error('줄이 없습니다')
    expect(within(row).getByText('판매 중')).toBeTruthy() // 상태 칩 (위쪽 거르기 버튼과 구별)
    expect(within(row).getByText('30,000원 · 배송비 3,000원')).toBeTruthy()
    expect(screen.getByText('30,000원 · 무료배송')).toBeTruthy()
    expect(list).toHaveBeenCalledWith(null, 1, 20, expect.anything())

    fireEvent.click(screen.getByRole('button', { name: '판매 중지', pressed: false }))
    await waitFor(() => expect(screen.getByTestId('where').textContent).toBe('/seller/products?status=STOPPED'))
    expect(list).toHaveBeenLastCalledWith('STOPPED', 0, 20, expect.anything()) // 거르기를 바꾸면 1쪽부터
  })

  it('판매 중지는 확인 창 없이 바로. 두 번 빠르게 눌러도 요청은 하나, 끝나면 다시 불러온다', async () => {
    list.mockResolvedValue(page([product(101)]))
    let resolve: (v: { productId: number; status: string }) => void = () => {}
    vi.mocked(sellerProductApi.changeStatus).mockReturnValue(new Promise((r) => (resolve = r)))
    renderAt()
    const row = (await screen.findByText('테스트 상품 101')).closest('li')
    if (!row) throw new Error('줄이 없습니다')
    const stop = within(row).getByRole('button', { name: '판매 중지' })

    act(() => {
      fireEvent.click(stop)
      fireEvent.click(stop)
    })
    expect(sellerProductApi.changeStatus).toHaveBeenCalledTimes(1)
    expect(sellerProductApi.changeStatus).toHaveBeenCalledWith(101, 'STOPPED')
    const callsBefore = list.mock.calls.length

    await act(async () => {
      resolve({ productId: 101, status: 'STOPPED' })
      await Promise.resolve()
    })
    expect(await screen.findByText('테스트 상품 101 판매를 중지했습니다.')).toBeTruthy()
    await waitFor(() => expect(list.mock.calls.length).toBeGreaterThan(callsBefore))
  })

  it('데모 기본 상품을 중지하려 하면(409) 안내', async () => {
    list.mockResolvedValue(page([product(101)]))
    vi.mocked(sellerProductApi.changeStatus).mockRejectedValue(new ApiError(409, 'DEMO_PRODUCT_PROTECTED', '데모 상품'))
    renderAt()
    const row = (await screen.findByText('테스트 상품 101')).closest('li')
    if (!row) throw new Error('줄이 없습니다')
    fireEvent.click(within(row).getByRole('button', { name: '판매 중지' }))

    expect(await screen.findByText('데모 판매자의 기본 상품은 판매 중지하거나 삭제할 수 없습니다.')).toBeTruthy()
  })

  it('삭제는 확인 창 뒤에만. 취소하면 보내지 않고, 삭제를 누르면 한 번 보낸다', async () => {
    list.mockResolvedValue(page([product(101)]))
    vi.mocked(sellerProductApi.remove).mockResolvedValue({ productId: 101, status: 'DELETED' })
    renderAt()
    const row = (await screen.findByText('테스트 상품 101')).closest('li')
    if (!row) throw new Error('줄이 없습니다')

    fireEvent.click(within(row).getByRole('button', { name: '삭제' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: '취소' }))
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
    expect(sellerProductApi.remove).not.toHaveBeenCalled()

    fireEvent.click(within(row).getByRole('button', { name: '삭제' }))
    fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: '삭제' }))
    expect(await screen.findByText('테스트 상품 101 상품을 삭제했습니다.')).toBeTruthy()
    expect(sellerProductApi.remove).toHaveBeenCalledTimes(1)
    expect(sellerProductApi.remove).toHaveBeenCalledWith(101)
  })

  it('수정 창은 그 줄 값으로 채우고(쉼표), 저장하면 숫자로 보낸다', async () => {
    list.mockResolvedValue(page([product(101, { price: 1_234_000, categoryId: 2, categoryName: '잡화' })]))
    vi.mocked(sellerProductApi.update).mockResolvedValue({ productId: 101, status: 'ON_SALE' })
    renderAt()
    const row = (await screen.findByText('테스트 상품 101')).closest('li')
    if (!row) throw new Error('줄이 없습니다')
    fireEvent.click(within(row).getByRole('button', { name: '수정' }))

    const dialog = await screen.findByRole('dialog')
    const price = dialog.querySelector<HTMLInputElement>('input[name="price"]')
    if (!price) throw new Error('가격 칸이 없습니다')
    expect(price.value).toBe('1,234,000')
    fireEvent.change(price, { target: { value: '25000' } })
    expect(price.value).toBe('25,000')
    fireEvent.click(within(dialog).getByRole('button', { name: '저장' }))

    expect(await screen.findByText('테스트 상품 101 상품을 수정했습니다.')).toBeTruthy()
    expect(sellerProductApi.update).toHaveBeenCalledWith(101, { name: '테스트 상품 101', categoryId: 2, price: 25000, shippingFee: 3000 })
  })

  it('등록 화면이 넘긴 알림을 보여 준다', async () => {
    list.mockResolvedValue(page([product(101)]))
    renderAt('/seller/products', { notice: '테스트 지갑 상품을 등록했습니다.' })
    expect(await screen.findByText('테스트 지갑 상품을 등록했습니다.')).toBeTruthy()
  })

  it('상품이 없으면 첫 상품 등록 안내', async () => {
    list.mockResolvedValue(page([]))
    renderAt()
    expect((await screen.findByRole('link', { name: '첫 상품 등록하기' })).getAttribute('href')).toBe('/seller/products/new')
  })
})