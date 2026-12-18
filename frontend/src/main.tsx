import { CssBaseline, ThemeProvider } from '@mui/material'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import App from './App'
import { theme } from './theme'

// index.html의 <div id="root">. "!"(없을 리 없다고 단정) 대신 직접 확인한다 (conventions.md 14장)
const rootElement = document.getElementById('root')
if (rootElement === null) {
  throw new Error('index.html에 #root 요소가 없습니다')
}

createRoot(rootElement).render(
  <StrictMode>
    <ThemeProvider theme={theme}>
      <CssBaseline />
      <App />
    </ThemeProvider>
  </StrictMode>,
)