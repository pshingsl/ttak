import { AppBar, Box, Button, Container, Toolbar, Typography } from '@mui/material'
import { Link as RouterLink, Outlet, useNavigate } from 'react-router'
import { logout } from '../auth/session'
import { useAuthStore } from '../stores/authStore'

/**
 * 구매자·판매자 화면의 틀 (UI-B, UI-S). 위쪽 막대 + 가운데 내용.
 * 메뉴는 화면을 만들 때마다 추가한다 (F-1 상품·장바구니·주문, F-2 판매자 센터)
 */
export default function MainLayout() {
  const session = useAuthStore((state) => state.session)
  const ready = useAuthStore((state) => state.ready)
  const navigate = useNavigate()
  const member = session?.kind === 'MEMBER' ? session : null

  async function handleLogout() {
    await logout().catch(() => undefined)
    void navigate('/')
  }

  return (
    <Box sx={{ minHeight: '100vh', bgcolor: 'grey.50' }}>
      <AppBar position="static" color="default" elevation={0} sx={{ borderBottom: 1, borderColor: 'divider' }}>
        {/*
          휴대폰 폭(375px)에서도 한 줄에 들어가게: 버튼 글자는 줄바꿈하지 않고, 좁은 화면에서는 여백을 줄인다.
          "& .MuiButton-root"는 이 막대 안의 모든 버튼에 같은 모양을 준다 (버튼마다 sx를 반복하지 않으려고)
        */}
        <Toolbar
          sx={{
            gap: { xs: 0.25, sm: 1 },
            px: { xs: 1, sm: 2 },
            '& .MuiButton-root': { whiteSpace: 'nowrap', minWidth: 0, px: { xs: 0.75, sm: 1 } },
          }}
        >
          <Typography component={RouterLink} to="/" variant="h6" sx={{ color: 'primary.main', textDecoration: 'none', mr: { xs: 0.5, sm: 2 } }}>
            딱
          </Typography>
          <Button component={RouterLink} to="/">
            상품
          </Button>
          {member && (
            <Button component={RouterLink} to="/cart">
              장바구니
            </Button>
          )}
          {member && (
            <Button component={RouterLink} to="/orders">
              주문 내역
            </Button>
          )}
          {member?.me?.isSeller && (
            <Button component={RouterLink} to="/seller">
              판매자 센터
            </Button>
          )}
          {/* 판매자가 아닌 회원은 같은 자리에 "판매하기" (F-2-1 결정). 내 정보를 받기 전(me === null)에는 둘 다 숨긴다 */}
          {member?.me && !member.me.isSeller && (
            <Button component={RouterLink} to="/seller/apply">
              판매하기
            </Button>
          )}
          <Box sx={{ flexGrow: 1 }} />
          {/* 로그인 복원 중에는 비워 둔다. 잠깐 "로그인" 버튼이 보였다가 닉네임으로 바뀌지 않게 (App.tsx) */}
          {ready &&
            (member ? (
              <>
                {/* 닉네임은 좁은 화면(xs)에서 숨긴다. 메뉴 버튼이 더 중요해서 */}
                <Typography variant="body2" color="text.secondary" noWrap sx={{ display: { xs: 'none', sm: 'block' } }}>
                  {member.member.nickname}님
                </Typography>
                {/* async 함수는 void로 감싸서 넘긴다 (no-misused-promises) */}
                <Button onClick={() => void handleLogout()}>로그아웃</Button>
              </>
            ) : (
              // 로그인하지 않았으면 로그인 화면으로 가는 버튼
              <Button component={RouterLink} to="/login" variant="contained" disableElevation>
                로그인
              </Button>
            ))}
        </Toolbar>
      </AppBar>
      <Container maxWidth="lg" sx={{ py: 4 }}>
        <Outlet />
      </Container>
    </Box>
  )
}