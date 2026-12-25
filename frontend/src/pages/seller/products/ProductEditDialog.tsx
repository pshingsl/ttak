import { Alert, Button, Dialog, DialogActions, DialogContent, DialogTitle } from '@mui/material'
import { type FormEvent, useRef, useState } from 'react'
import { ApiError, errorMessage } from '../../../api/envelope'
import type { Category } from '../../../api/products'
import { sellerProductApi, type SellerProduct } from '../../../api/sellerProducts.ts'
import ProductFields from './ProductFields'
import {
  checkProduct,
  productFieldOfServer,
  toProductInput,
  valuesOf,
  type ProductErrors,
  type ProductField,
  type ProductValues,
} from './productForm'

/**
 * 상품 수정 창 (UI-S-02, FR-PRD-02, api.md 4.5-2). 목록의 한 줄 값으로 채운다 (F-2-2 결정: 내 상품 하나 조회 API가 없음).
 *  - 이름·카테고리·가격·배송비만 바꾼다. 이미지 교체는 P2(FR-PRD-06), 상태는 목록의 버튼으로
 *  - 이미 들어온 주문은 주문 시점 가격이라 바뀌지 않는다 (POL-05). 그 사실을 창에 알린다
 *  - 저장 중에는 창을 닫지 않고, 두 번 누름을 useRef로 막는다
 *
 * 부모가 key={product.productId}로 그려서, 다른 상품을 열면 새로 채운다
 */
interface Props {
  product: SellerProduct
  categories: Category[]
  onClose: () => void
  /** 저장이 끝났을 때 (부모가 목록을 다시 부르고 알린다) */
  onSaved: (name: string) => void
  /** 상품이 이미 없을 때 (다른 탭에서 삭제) */
  onGone: () => void
}

export default function ProductEditDialog({ product, categories, onClose, onSaved, onGone }: Props) {
  const [values, setValues] = useState<ProductValues>(() => valuesOf(product))
  const [touched, setTouched] = useState<Partial<Record<ProductField, boolean>>>({})
  const [serverErrors, setServerErrors] = useState<ProductErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const busy = useRef(false)

  const clientErrors = checkProduct(values)
  function errorOf(field: ProductField): string | undefined {
    return serverErrors[field] ?? (touched[field] ? clientErrors[field] : undefined)
  }

  async function save(event: FormEvent) {
    event.preventDefault()
    if (busy.current) {
      return
    }
    setTouched({ name: true, categoryId: true, price: true, shippingFee: true })
    if (Object.keys(clientErrors).length > 0) {
      return
    }
    busy.current = true
    setSaving(true)
    setFormError(null)
    try {
      const input = toProductInput(values)
      await sellerProductApi.update(product.productId, input)
      onSaved(input.name)
    } catch (e) {
      if (e instanceof ApiError && e.code === 'PRODUCT_NOT_FOUND') {
        onGone()
        return
      }
      if (e instanceof ApiError && e.code === 'CATEGORY_NOT_FOUND') {
        setServerErrors({ categoryId: '없는 카테고리입니다. 다시 골라 주세요' })
        return
      }
      if (e instanceof ApiError && e.code === 'INVALID_INPUT' && e.fields.length > 0) {
        const next: ProductErrors = {}
        for (const { field, reason } of e.fields) {
          const mine = productFieldOfServer(field)
          if (mine) {
            next[mine] = reason
          }
        }
        setServerErrors(next)
        return
      }
      setFormError(errorMessage(e))
    } finally {
      busy.current = false
      setSaving(false)
    }
  }

  return (
    <Dialog
      open
      onClose={() => {
        if (!saving) {
          onClose()
        }
      }}
      fullWidth
      maxWidth="sm"
      aria-labelledby="product-edit-title"
    >
      <form noValidate onSubmit={(event) => void save(event)}>
        <DialogTitle id="product-edit-title">상품 수정</DialogTitle>
        <DialogContent>
          <Alert severity="info" sx={{ mb: 2 }}>
            이미 들어온 주문은 주문할 때의 가격 그대로입니다. 이미지는 바꿀 수 없습니다.
          </Alert>
          <ProductFields
            values={values}
            categories={categories}
            errorOf={errorOf}
            onChange={(field, value) => {
              setValues((previous) => ({ ...previous, [field]: value }))
              setServerErrors((previous) => ({ ...previous, [field]: undefined }))
            }}
            onLeave={(field) => setTouched((previous) => ({ ...previous, [field]: true }))}
            disabled={saving}
          />
          {formError && <Alert severity="error">{formError}</Alert>}
        </DialogContent>
        <DialogActions>
          <Button onClick={onClose} disabled={saving}>
            취소
          </Button>
          <Button type="submit" variant="contained" disabled={saving}>
            {saving ? '저장하는 중…' : '저장'}
          </Button>
        </DialogActions>
      </form>
    </Dialog>
  )
}