import { Box, Stack, Tab, Tabs, Typography } from '@mui/material'
import { Link as RouterLink, Outlet, useLocation } from 'react-router'

/**
 * 판매자 센터의 틀 (UI-S, F-2 결정: 위쪽 탭). 제목 아래 탭 + 탭 내용(Outlet).
 * 탭은 화면을 만들 때마다 추가한다 (F-2-2 상품, F-2-3 주문, F-2-4 정산).
 * 휴대폰 폭에서는 탭이 넘치면 옆으로 밀어 볼 수 있다 (variant="scrollable")
 */
const TABS = [
  { label: '상품', path: '/seller/products' },
  { label: '주문', path: '/seller/orders' },
  { label: '정산', path: '/seller/settlements' },
] as const

export default function SellerLayout() {
  const { pathname } = useLocation()
  // /seller/products/new 처럼 하위 주소도 그 탭으로 본다
  const current = TABS.find((tab) => pathname === tab.path || pathname.startsWith(`${tab.path}/`))

  return (
    <Stack spacing={2}>
      <Typography variant="h5" component="h1">
        판매자 센터
      </Typography>
      <Box sx={{ borderBottom: 1, borderColor: 'divider' }}>
        <Tabs value={current?.path ?? false} variant="scrollable" scrollButtons={false} aria-label="판매자 센터 메뉴">
          {TABS.map((tab) => (
            <Tab key={tab.path} label={tab.label} value={tab.path} component={RouterLink} to={tab.path} />
          ))}
        </Tabs>
      </Box>
      <Outlet />
    </Stack>
  )
}