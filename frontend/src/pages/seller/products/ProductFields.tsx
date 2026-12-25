import { InputAdornment, MenuItem, Stack, TextField } from '@mui/material'
import type { Category } from '../../../api/products'
import { formatAmountInput, NAME_MAX, PRICE_INPUT_MAX, type ProductField, type ProductValues } from './productForm'

/**
 * 상품 이름·카테고리·가격·배송비 칸 (등록 화면과 수정 창이 같이 쓴다, F-2-2).
 * 규칙과 오류 문장은 productForm.ts. 이 조각은 그리기만 한다
 */
interface Props {
  values: ProductValues
  categories: Category[]
  /** 그 칸에 보여줄 오류 (없으면 undefined) */
  errorOf: (field: ProductField) => string | undefined
  onChange: (field: ProductField, value: string) => void
  /** 칸을 떠날 때 (그때부터 오류를 보여준다) */
  onLeave: (field: ProductField) => void
  disabled?: boolean
}

export default function ProductFields({ values, categories, errorOf, onChange, onLeave, disabled = false }: Props) {
  function common(field: ProductField) {
    const error = errorOf(field)
    return {
      name: field,
      error: error !== undefined,
      helperText: error ?? ' ',
      onBlur: () => onLeave(field),
      disabled,
      required: true,
      fullWidth: true,
    }
  }

  return (
    <Stack spacing={1}>
      <TextField
        {...common('name')}
        label="상품 이름"
        value={values.name}
        onChange={(event) => onChange('name', event.target.value)}
        slotProps={{ htmlInput: { maxLength: NAME_MAX } }}
      />
      <TextField
        {...common('categoryId')}
        select
        label="카테고리"
        value={values.categoryId}
        onChange={(event) => onChange('categoryId', event.target.value)}
      >
        {categories.map((category) => (
          <MenuItem key={category.categoryId} value={String(category.categoryId)}>
            {category.name}
          </MenuItem>
        ))}
      </TextField>
      <Stack direction={{ xs: 'column', sm: 'row' }} spacing={{ xs: 1, sm: 2 }}>
        <TextField
          {...common('price')}
          label="가격"
          value={values.price}
          onChange={(event) => onChange('price', formatAmountInput(event.target.value))}
          slotProps={{
            htmlInput: { maxLength: PRICE_INPUT_MAX, inputMode: 'numeric' },
            input: { endAdornment: <InputAdornment position="end">원</InputAdornment> },
          }}
        />
        <TextField
          {...common('shippingFee')}
          label="배송비"
          placeholder="무료배송은 0"
          value={values.shippingFee}
          onChange={(event) => onChange('shippingFee', formatAmountInput(event.target.value))}
          slotProps={{
            htmlInput: { maxLength: PRICE_INPUT_MAX, inputMode: 'numeric' },
            input: { endAdornment: <InputAdornment position="end">원</InputAdornment> },
          }}
        />
      </Stack>
    </Stack>
  )
}