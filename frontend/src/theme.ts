import { createTheme } from '@mui/material/styles'

/**
 * MUI 테마 (tech-stack.md 3장). 글꼴 파일을 따로 받지 않고 운영체제의 한글 글꼴을 쓴다
 * (라이브러리를 늘리지 않기 위해. 윈도우는 맑은 고딕, 맥은 Apple SD Gothic Neo)
 */
export const theme = createTheme({
  typography: {
    fontFamily: [
      '-apple-system',
      'BlinkMacSystemFont',
      '"Apple SD Gothic Neo"',
      '"Malgun Gothic"',
      '"맑은 고딕"',
      'sans-serif',
    ].join(','),
  },
  palette: {
    primary: { main: '#2f5bd3' },
  },
})