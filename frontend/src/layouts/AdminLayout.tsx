import { AppBar, Box, Button, Container, Toolbar, Typography } from '@mui/material'
import { Link as RouterLink, Outlet, useNavigate } from 'react-router'
import { logout } from '../auth/session'
import { useAuthStore } from '../stores/authStore'

/**
 * 관리자 화면의 틀 (UI-A). 구매자 화면과 색을 달리 해 관리자 화면인 것을 바로 알게 한다.
 * 메뉴(판매자 신청, 수수료율, 정산, 지급)는 F-3에서 추가한다
 */
export default function AdminLayout() {
  const session = useAuthStore((state) => state.session)
  const navigate = useNavigate()

  async function handleLogout() {
    await logout().catch(() => undefined)
    void navigate('/admin/login')
  }

  return (
    <Box sx={{ minHeight: '100vh', bgcolor: 'grey.100' }}>
      <AppBar position="static" color="primary" elevation={0}>
        <Toolbar sx={{ gap: 1 }}>
          <Typography component={RouterLink} to="/admin" variant="h6" sx={{ color: 'inherit', textDecoration: 'none', mr: 2 }}>
            딱 관리자
          </Typography>
          <Box sx={{ flexGrow: 1 }} />
          {session?.kind === 'ADMIN' && (
            <Typography variant="body2">{session.admin.name}</Typography>
          )}
          <Button color="inherit" onClick={() => void handleLogout()}>
            로그아웃
          </Button>
        </Toolbar>
      </AppBar>
      <Container maxWidth="xl" sx={{ py: 4 }}>
        <Outlet />
      </Container>
    </Box>
  )
}