// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { StrictMode } from 'react'
import { MemoryRouter, Route, Routes, useLocation } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '../../../api/envelope'
import { productApi } from '../../../api/products'
import { sellerProductApi, type UploadedImage } from '../../../api/sellerProducts.ts'
import ProductCreatePage from './ProductCreatePage'

/**
 * 상품 등록 화면 테스트 (F-2-2). 서버는 가짜로 바꾼다. 값은 모두 가짜 (conventions.md 16장).
 * 확인하는 것: 이미지는 고르자마자 올림, 화면 미리 검사, 서버 이미지 오류, 늦게 끝난 이전 업로드는 버림,
 *             이미지 없이는 등록 안 함, 보내는 값(숫자·imageId), 두 번 눌러도 한 번, 등록 뒤 목록으로 알림과 함께
 */
vi.mock('../../../api/sellerProducts', () => ({ sellerProductApi: { uploadImage: vi.fn(), create: vi.fn() } }))
vi.mock('../../../api/products', () => ({ productApi: { categories: vi.fn() } }))

const upload = vi.mocked(sellerProductApi.uploadImage)
const create = vi.mocked(sellerProductApi.create)

function ListStub() {
  const location = useLocation()
  return <div>목록 화면 {JSON.stringify(location.state)}</div>
}

function renderPage() {
  render(
    <StrictMode>
      <MemoryRouter initialEntries={['/seller/products/new']}>
        <Routes>
          <Route path="/seller/products/new" element={<ProductCreatePage />} />
          <Route path="/seller/products" element={<ListStub />} />
        </Routes>
      </MemoryRouter>
    </StrictMode>,
  )
}

function image(name: string, type = 'image/png', size = 1000): File {
  const file = new File(['x'], name, { type })
  Object.defineProperty(file, 'size', { value: size })
  return file
}

function chooseFile(file: File) {
  fireEvent.change(screen.getByLabelText('대표 이미지 파일'), { target: { files: [file] } })
}

function input(name: string): HTMLInputElement {
  const element = document.querySelector<HTMLInputElement>(`input[name="${name}"]`)
  if (!element) throw new Error(`${name} 칸이 없습니다`)
  return element
}

async function fillFields() {
  fireEvent.change(input('name'), { target: { value: ' 테스트 지갑 ' } })
  fireEvent.mouseDown(await screen.findByRole('combobox', { name: /카테고리/ }))
  fireEvent.click(within(screen.getByRole('listbox')).getByRole('option', { name: '잡화' }))
  fireEvent.change(input('price'), { target: { value: '30000' } })
  fireEvent.change(input('shippingFee'), { target: { value: '0' } })
}

beforeEach(() => {
  vi.mocked(productApi.categories).mockResolvedValue([
    { categoryId: 1, code: 'CLOTHING', name: '의류' },
    { categoryId: 2, code: 'GOODS', name: '잡화' },
  ])
  // jsdom에는 미리보기 주소 만들기가 없다
  URL.createObjectURL = vi.fn((file: Blob) => `blob:preview-${file instanceof File ? file.name : 'blob'}`)
  URL.revokeObjectURL = vi.fn()
})
afterEach(() => {
  cleanup()
  vi.resetAllMocks()
})

describe('ProductCreatePage', () => {
  it('SVG·5MB 초과는 화면에서 막고 올리지 않는다', async () => {
    renderPage()
    await screen.findByRole('button', { name: '이미지 고르기' })

    chooseFile(image('a.svg', 'image/svg+xml'))
    expect(await screen.findByText('JPEG, PNG, WebP 이미지만 올릴 수 있습니다')).toBeTruthy()
    chooseFile(image('b.png', 'image/png', 5 * 1024 * 1024 + 1))
    expect(await screen.findByText('이미지는 5MB 이하만 올릴 수 있습니다')).toBeTruthy()
    expect(upload).not.toHaveBeenCalled()
  })

  it('이미지 없이 등록을 누르면 "대표 이미지를 올려 주세요", 보내지 않는다', async () => {
    renderPage()
    await fillFields()
    fireEvent.click(screen.getByRole('button', { name: '등록' }))
    expect(await screen.findByText('대표 이미지를 올려 주세요')).toBeTruthy()
    expect(create).not.toHaveBeenCalled()
  })

  it('서버가 이미지가 아니라고 하면(IMAGE_TYPE_NOT_ALLOWED) 안내하고 미리보기를 지운다', async () => {
    upload.mockRejectedValue(new ApiError(400, 'IMAGE_TYPE_NOT_ALLOWED', '허용하지 않는 이미지'))
    renderPage()
    await screen.findByRole('button', { name: '이미지 고르기' })
    chooseFile(image('fake.png'))

    expect(await screen.findByText(/파일 내용이 이미지가 아닙니다/)).toBeTruthy()
    expect(screen.queryByAltText('대표 이미지 미리보기')).toBeNull()
  })

  it('올리는 중에 다른 이미지를 고르면, 늦게 끝난 앞의 업로드 결과는 버린다', async () => {
    let finishFirst: (v: UploadedImage) => void = () => {}
    upload
      .mockReturnValueOnce(new Promise((r) => (finishFirst = r)))
      .mockResolvedValueOnce({ imageId: 43, imageUrl: '/images/products/2026/12/b.png' })
    create.mockResolvedValue({ productId: 100 })
    renderPage()
    await screen.findByRole('button', { name: '이미지 고르기' })

    chooseFile(image('first.png'))
    chooseFile(image('second.png'))
    await waitFor(() => expect(screen.getByRole('button', { name: '등록' })).toHaveProperty('disabled', false))
    await act(async () => {
      finishFirst({ imageId: 42, imageUrl: '/images/products/2026/12/a.png' })
      await Promise.resolve()
    })

    await fillFields()
    fireEvent.click(screen.getByRole('button', { name: '등록' }))
    await waitFor(() => expect(create).toHaveBeenCalledTimes(1))
    expect(create.mock.calls[0]?.[0].mainImageId).toBe(43) // 나중에 고른 이미지
    expect(screen.getByAltText('대표 이미지 미리보기').getAttribute('src')).toBe('blob:preview-second.png') // 미리보기도 나중 것
  })

  it('등록: 숫자와 imageId를 보내고, 두 번 빠르게 눌러도 한 번, 끝나면 목록으로 알림과 함께', async () => {
    upload.mockResolvedValue({ imageId: 42, imageUrl: '/images/products/2026/12/a.png' })
    let resolve: (v: { productId: number }) => void = () => {}
    create.mockReturnValue(new Promise((r) => (resolve = r)))
    renderPage()
    await screen.findByRole('button', { name: '이미지 고르기' })
    chooseFile(image('wallet.png'))
    await screen.findByRole('button', { name: '다른 이미지로 바꾸기' })
    await fillFields()
    await waitFor(() => expect(screen.getByRole('button', { name: '등록' })).toHaveProperty('disabled', false))

    const submit = screen.getByRole('button', { name: '등록' })
    act(() => {
      fireEvent.click(submit)
      fireEvent.click(submit)
    })
    expect(create).toHaveBeenCalledTimes(1)
    expect(create).toHaveBeenCalledWith({ name: '테스트 지갑', categoryId: 2, price: 30000, shippingFee: 0, mainImageId: 42 })

    await act(async () => {
      resolve({ productId: 100 })
      await Promise.resolve()
    })
    expect(await screen.findByText(/목록 화면/)).toBeTruthy()
    expect(screen.getByText(/테스트 지갑 상품을 등록했습니다/)).toBeTruthy()
  })

  it('데모 판매자 상품 20개(409 DEMO_PRODUCT_LIMIT)면 안내', async () => {
    upload.mockResolvedValue({ imageId: 42, imageUrl: '/images/products/2026/12/a.png' })
    create.mockRejectedValue(new ApiError(409, 'DEMO_PRODUCT_LIMIT', '데모 상한'))
    renderPage()
    await screen.findByRole('button', { name: '이미지 고르기' })
    chooseFile(image('wallet.png'))
    await screen.findByRole('button', { name: '다른 이미지로 바꾸기' })
    await fillFields()
    await waitFor(() => expect(screen.getByRole('button', { name: '등록' })).toHaveProperty('disabled', false))
    fireEvent.click(screen.getByRole('button', { name: '등록' }))

    expect(await screen.findByText(/데모 판매자는 상품을 20개까지/)).toBeTruthy()
  })
})