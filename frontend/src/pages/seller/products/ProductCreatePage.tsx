import AddPhotoAlternateOutlinedIcon from '@mui/icons-material/AddPhotoAlternateOutlined'
import { Alert, Box, Button, CircularProgress, Paper, Stack, Typography } from '@mui/material'
import { type ChangeEvent, type FormEvent, useEffect, useRef, useState } from 'react'
import { Link as RouterLink, useNavigate } from 'react-router'
import { ApiError, errorMessage } from '../../../api/envelope'
import { productApi } from '../../../api/products'
import { sellerProductApi } from '../../../api/sellerProducts.ts'
import QueryError from '../../../components/QueryError'
import { useApiQuery } from '../../../hooks/useApiQuery'
import ProductFields from './ProductFields'
import {
  checkImageFile,
  checkProduct,
  EMPTY_PRODUCT,
  IMAGE_ACCEPT,
  imageErrorMessage,
  productFieldOfServer,
  toProductInput,
  type ProductErrors,
  type ProductField,
  type ProductValues,
} from './productForm'

/**
 * 상품 등록 (UI-S-02, FR-PRD-01, api.md 4.5, 4.5-1). 승인된 판매자 (router.tsx).
 *
 *  - 대표 이미지는 **고르자마자 서버에 올린다** (F-2-2 결정). 크기·형식 오류를 바로 알려 주고, 등록 때는 imageId만 보낸다.
 *    등록을 하지 않고 떠나면 올린 이미지는 서버에 쓰이지 않은 채 남는다 (약점과 대안 ①)
 *  - 미리보기는 고른 파일을 브라우저에서 바로 보여준다 (URL.createObjectURL). 서버 주소를 기다리지 않는다
 *  - 이미지를 올리는 중에 다른 파일을 고르면, 늦게 끝난 이전 업로드 결과는 버린다 (uploadSeq)
 *  - 등록·업로드 모두 두 번 누름을 useRef로 막는다 (conventions.md 14장)
 *  - 등록이 끝나면 내 상품 목록으로 가서 "등록했습니다"를 알린다
 */

interface ImageState {
  /** 미리보기 주소 (브라우저 안의 blob: 주소) */
  previewUrl: string
  /** 서버가 준 이미지 번호. 올리는 중이면 null */
  imageId: number | null
}

export default function ProductCreatePage() {
  const navigate = useNavigate()
  const categories = useApiQuery('categories', (signal) => productApi.categories(signal))

  const [values, setValues] = useState<ProductValues>(EMPTY_PRODUCT)
  const [touched, setTouched] = useState<Partial<Record<ProductField, boolean>>>({})
  const [serverErrors, setServerErrors] = useState<ProductErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const busy = useRef(false)

  const [image, setImage] = useState<ImageState | null>(null)
  const [imageError, setImageError] = useState<string | null>(null)
  const uploadSeq = useRef(0)
  const fileInput = useRef<HTMLInputElement>(null)

  // 미리보기 주소는 다 쓰면 돌려준다 (브라우저 메모리)
  useEffect(() => {
    const url = image?.previewUrl
    return () => {
      if (url) {
        URL.revokeObjectURL(url)
      }
    }
  }, [image?.previewUrl])

  const clientErrors = checkProduct(values)
  function errorOf(field: ProductField): string | undefined {
    return serverErrors[field] ?? (touched[field] ? clientErrors[field] : undefined)
  }

  async function chooseImage(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0]
    event.target.value = '' // 같은 파일을 다시 골라도 change가 오게
    if (!file) {
      return
    }
    const problem = checkImageFile(file)
    if (problem) {
      setImageError(problem)
      return
    }
    const seq = ++uploadSeq.current
    setImageError(null)
    setImage({ previewUrl: URL.createObjectURL(file), imageId: null })
    try {
      const uploaded = await sellerProductApi.uploadImage(file)
      if (seq === uploadSeq.current) {
        setImage((previous) => (previous ? { ...previous, imageId: uploaded.imageId } : previous))
      }
    } catch (e) {
      if (seq === uploadSeq.current) {
        setImage(null)
        setImageError((e instanceof ApiError ? imageErrorMessage(e.code) : null) ?? errorMessage(e))
      }
    }
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy.current) {
      return
    }
    setTouched({ name: true, categoryId: true, price: true, shippingFee: true })
    if (image === null) {
      setImageError('대표 이미지를 올려 주세요')
    }
    if (Object.keys(clientErrors).length > 0 || image?.imageId == null) {
      return
    }
    busy.current = true
    setSubmitting(true)
    setFormError(null)
    try {
      const input = toProductInput(values)
      await sellerProductApi.create({ ...input, mainImageId: image.imageId })
      void navigate('/seller/products', { state: { notice: `${input.name} 상품을 등록했습니다.` } })
    } catch (e) {
      handleError(e)
    } finally {
      busy.current = false
      setSubmitting(false)
    }
  }

  function handleError(e: unknown) {
    if (e instanceof ApiError) {
      const imageMessage = imageErrorMessage(e.code)
      if (imageMessage) {
        setImage(null) // 그 이미지는 쓸 수 없다. 다시 고르게 한다
        setImageError(imageMessage)
        return
      }
      if (e.code === 'CATEGORY_NOT_FOUND') {
        setServerErrors({ categoryId: '없는 카테고리입니다. 다시 골라 주세요' })
        return
      }
      if (e.code === 'INVALID_INPUT' && e.fields.length > 0) {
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
      if (e.code === 'DEMO_PRODUCT_LIMIT') {
        setFormError('데모 판매자는 상품을 20개까지 등록할 수 있습니다. 다른 상품을 삭제한 뒤 등록해 주세요.')
        return
      }
    }
    setFormError(errorMessage(e))
  }

  const uploading = image !== null && image.imageId === null

  return (
    <Paper component="form" noValidate onSubmit={(event) => void submit(event)} sx={{ p: 3, maxWidth: 720 }}>
      <Stack spacing={2}>
        <Typography variant="h6" component="h2">
          상품 등록
        </Typography>
        {categories.error && <QueryError error={categories.error} onRetry={categories.reload} />}

        <Box>
          <Typography sx={{ fontWeight: 600, mb: 1 }}>대표 이미지</Typography>
          <Stack direction="row" spacing={2} sx={{ alignItems: 'center' }}>
            <Box
              sx={{
                width: 120,
                height: 120,
                flexShrink: 0,
                bgcolor: 'grey.100',
                border: 1,
                borderColor: imageError ? 'error.main' : 'divider',
                borderRadius: 1,
                overflow: 'hidden',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                position: 'relative',
              }}
            >
              {image ? (
                <Box component="img" src={image.previewUrl} alt="대표 이미지 미리보기" sx={{ width: '100%', height: '100%', objectFit: 'cover' }} />
              ) : (
                <AddPhotoAlternateOutlinedIcon sx={{ color: 'grey.400', fontSize: 40 }} />
              )}
              {uploading && (
                <Box sx={{ position: 'absolute', inset: 0, bgcolor: 'rgba(255,255,255,0.6)', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
                  <CircularProgress size={28} aria-label="이미지를 올리는 중" />
                </Box>
              )}
            </Box>
            <Stack spacing={0.5}>
              <Button variant="outlined" onClick={() => fileInput.current?.click()} disabled={submitting}>
                {image ? '다른 이미지로 바꾸기' : '이미지 고르기'}
              </Button>
              <Typography variant="caption" color="text.secondary">
                JPEG·PNG·WebP, 5MB 이하
              </Typography>
            </Stack>
            <input
              ref={fileInput}
              type="file"
              accept={IMAGE_ACCEPT}
              hidden
              aria-label="대표 이미지 파일"
              onChange={(event) => void chooseImage(event)}
            />
          </Stack>
          {imageError && (
            <Typography variant="caption" color="error" sx={{ display: 'block', mt: 1 }}>
              {imageError}
            </Typography>
          )}
        </Box>

        <ProductFields
          values={values}
          categories={categories.data ?? []}
          errorOf={errorOf}
          onChange={(field, value) => {
            setValues((previous) => ({ ...previous, [field]: value }))
            setServerErrors((previous) => ({ ...previous, [field]: undefined }))
          }}
          onLeave={(field) => setTouched((previous) => ({ ...previous, [field]: true }))}
          disabled={submitting}
        />

        {formError && <Alert severity="error">{formError}</Alert>}
        <Stack direction="row" spacing={1} sx={{ justifyContent: 'flex-end' }}>
          <Button component={RouterLink} to="/seller/products" disabled={submitting}>
            취소
          </Button>
          <Button type="submit" variant="contained" disabled={submitting || uploading}>
            {submitting ? '등록하는 중…' : uploading ? '이미지를 올리는 중…' : '등록'}
          </Button>
        </Stack>
      </Stack>
    </Paper>
  )
}