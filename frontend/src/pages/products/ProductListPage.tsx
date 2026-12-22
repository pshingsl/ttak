import SearchIcon from '@mui/icons-material/Search'
import {
  Box,
  Button,
  Card,
  CardActionArea,
  CardContent,
  Chip,
  LinearProgress,
  Pagination,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import type { FormEvent } from 'react'
import { Link as RouterLink, useSearchParams } from 'react-router'
import { productApi, type Category, type Product } from '../../api/products'
import ProductImage from '../../components/ProductImage'
import QueryError from '../../components/QueryError'
import { useApiQuery } from '../../hooks/useApiQuery'
import { formatShippingFee, formatWon } from '../../utils/format'
import {
  KEYWORD_MAX_LENGTH,
  normalizeKeyword,
  parseProductFilter,
  toProductSearch,
  toSearchParams,
  type ProductFilter,
} from './productSearch'

/**
 * 상품 목록 (UI-B-02, FR-PRD-03). 로그인 없이 볼 수 있다.
 *  - 검색 조건(카테고리·검색어·페이지)은 주소창에 둔다 (F-1 결정). 조건을 바꾸면 주소가 바뀌고, 주소가 바뀌면 다시 불러온다
 *  - 페이지 번호로 넘긴다 (F-1 결정). 한 페이지 20개 (api.md 1.5)
 *  - 판매 중이고 판매자가 승인된 상품만 서버가 준다 (api.md 4.6). 화면에서 따로 거르지 않는다
 */
export default function ProductListPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const filter = parseProductFilter(searchParams)
  // 같은 조건이면 같은 문자열 → 그대로면 다시 부르지 않는다 (주소에 쓸모없는 값이 붙어 있어도)
  const filterKey = toSearchParams(filter).toString()

  const products = useApiQuery(`products?${filterKey}`, (signal) => productApi.search(toProductSearch(filter), signal))
  const categories = useApiQuery('categories', (signal) => productApi.categories(signal))

  function changeFilter(next: ProductFilter) {
    setSearchParams(toSearchParams(next))
    window.scrollTo({ top: 0 })
  }

  function handleSearch(keyword: string | null) {
    // 검색어를 바꾸면 1페이지부터 (카테고리는 그대로)
    changeFilter({ ...filter, keyword, page: 1 })
  }

  function handleCategory(categoryId: number | null) {
    changeFilter({ ...filter, categoryId, page: 1 })
  }

  const page = products.data
  const isFiltered = filter.categoryId !== null || filter.keyword !== null

  return (
    <Stack spacing={3}>
      {/* key: 뒤로 가기로 주소의 검색어가 바뀌면 입력칸도 그 값으로 다시 그린다 */}
      <SearchForm key={filter.keyword ?? ''} initialKeyword={filter.keyword ?? ''} onSearch={handleSearch} />

      <CategoryChips
        categories={categories.data ?? []}
        selectedId={filter.categoryId}
        onSelect={handleCategory}
      />

      {products.error && <QueryError error={products.error} onRetry={products.reload} />}

      {/* 다시 불러오는 동안 이전 목록은 그대로 두고 위에 진행 막대만 보여준다 (useApiQuery 주석) */}
      <Box sx={{ height: 4 }}>{products.loading && <LinearProgress aria-label="상품을 불러오는 중" />}</Box>

      {page && (
        <>
          <Typography variant="body2" color="text.secondary">
            {filter.keyword !== null && `"${filter.keyword}" 검색 결과 `}총 {page.totalElements.toLocaleString('ko-KR')}개
          </Typography>

          {page.content.length === 0 ? (
            <EmptyResult
              {...emptyResult(page.totalElements, isFiltered, {
                toFirstPage: () => changeFilter({ ...filter, page: 1 }),
                showAll: () => changeFilter({ categoryId: null, keyword: null, page: 1 }),
              })}
            />
          ) : (
            <ProductGrid products={page.content} />
          )}

          {page.totalPages > 1 && (
            <Box sx={{ display: 'flex', justifyContent: 'center' }}>
              <Pagination
                count={page.totalPages}
                page={Math.min(filter.page, page.totalPages)}
                onChange={(_event, value) => changeFilter({ ...filter, page: value })}
                color="primary"
              />
            </Box>
          )}
        </>
      )}
    </Stack>
  )
}

/** 검색어 입력. 입력하는 동안은 주소를 바꾸지 않고, 검색 버튼(또는 Enter)을 누를 때만 바꾼다 */
function SearchForm({ initialKeyword, onSearch }: { initialKeyword: string; onSearch: (keyword: string | null) => void }) {
  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const value = new FormData(event.currentTarget).get('keyword')
    onSearch(normalizeKeyword(typeof value === 'string' ? value : null))
  }

  return (
    <Paper component="form" role="search" onSubmit={handleSubmit} sx={{ p: 2, display: 'flex', gap: 1 }}>
      <TextField
        name="keyword"
        defaultValue={initialKeyword}
        placeholder="상품 이름으로 검색"
        size="small"
        fullWidth
        slotProps={{ htmlInput: { maxLength: KEYWORD_MAX_LENGTH, 'aria-label': '상품 이름 검색어' } }}
      />
      <Button type="submit" variant="contained" disableElevation startIcon={<SearchIcon />} sx={{ flexShrink: 0 }}>
        검색
      </Button>
    </Paper>
  )
}

/**
 * 카테고리 선택. "전체" + 서버가 준 카테고리.
 * 카테고리를 못 불러와도 목록은 볼 수 있어야 하므로, 실패하면 "전체"만 보여준다
 */
function CategoryChips({
  categories,
  selectedId,
  onSelect,
}: {
  categories: Category[]
  selectedId: number | null
  onSelect: (categoryId: number | null) => void
}) {
  return (
    <Stack direction="row" sx={{ gap: 1, flexWrap: 'wrap' }} role="group" aria-label="카테고리">
      <Chip
        label="전체"
        color={selectedId === null ? 'primary' : 'default'}
        variant={selectedId === null ? 'filled' : 'outlined'}
        onClick={() => onSelect(null)}
        aria-pressed={selectedId === null}
      />
      {categories.map((category) => {
        const selected = category.categoryId === selectedId
        return (
          <Chip
            key={category.categoryId}
            label={category.name}
            color={selected ? 'primary' : 'default'}
            variant={selected ? 'filled' : 'outlined'}
            onClick={() => onSelect(category.categoryId)}
            aria-pressed={selected}
          />
        )
      })}
    </Stack>
  )
}

/** 상품 카드 격자. 화면 너비에 따라 2~4열 */
function ProductGrid({ products }: { products: Product[] }) {
  return (
    <Box
      component="ul"
      sx={{
        listStyle: 'none',
        p: 0,
        m: 0,
        display: 'grid',
        gap: 2,
        gridTemplateColumns: { xs: 'repeat(2, 1fr)', sm: 'repeat(3, 1fr)', md: 'repeat(4, 1fr)' },
      }}
    >
      {products.map((product) => (
        <li key={product.productId}>
          <Card variant="outlined" sx={{ height: '100%' }}>
            <CardActionArea component={RouterLink} to={`/products/${product.productId}`} sx={{ height: '100%' }}>
              <ProductImage url={product.mainImageUrl} alt={product.name} />
              <CardContent>
                <Typography variant="caption" color="text.secondary">
                  {product.sellerName}
                </Typography>
                <Typography
                  sx={{
                    // 긴 이름은 두 줄까지만 보여주고 말줄임
                    display: '-webkit-box',
                    WebkitLineClamp: 2,
                    WebkitBoxOrient: 'vertical',
                    overflow: 'hidden',
                    minHeight: '3em',
                  }}
                >
                  {product.name}
                </Typography>
                <Typography variant="h6" component="p">
                  {formatWon(product.price)}
                </Typography>
                <Typography variant="caption" color="text.secondary">
                  {formatShippingFee(product.shippingFee)}
                </Typography>
              </CardContent>
            </CardActionArea>
          </Card>
        </li>
      ))}
    </Box>
  )
}

/**
 * 결과가 비었을 때의 안내 문구와 버튼.
 *  - 상품은 있는데 이 페이지가 비었음: 주소의 page가 마지막 페이지보다 큼 (예: ?page=99) → 첫 페이지로
 *  - 조건에 맞는 상품이 없음 → 전체 상품 보기
 *  - 판매 중인 상품이 하나도 없음 → 버튼 없음
 */
function emptyResult(
  totalElements: number,
  isFiltered: boolean,
  actions: { toFirstPage: () => void; showAll: () => void },
): { message: string; action: { label: string; onClick: () => void } | null } {
  if (totalElements > 0) {
    return { message: '이 페이지에는 상품이 없습니다.', action: { label: '첫 페이지로', onClick: actions.toFirstPage } }
  }
  if (isFiltered) {
    return { message: '조건에 맞는 상품이 없습니다.', action: { label: '전체 상품 보기', onClick: actions.showAll } }
  }
  return { message: '아직 판매 중인 상품이 없습니다.', action: null }
}

function EmptyResult({
  message,
  action,
}: {
  message: string
  action: { label: string; onClick: () => void } | null
}) {
  return (
    <Paper variant="outlined" sx={{ p: 6, textAlign: 'center' }}>
      <Typography color="text.secondary" gutterBottom>
        {message}
      </Typography>
      {action && <Button onClick={action.onClick}>{action.label}</Button>}
    </Paper>
  )
}