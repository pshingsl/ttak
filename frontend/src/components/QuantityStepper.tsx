import AddIcon from '@mui/icons-material/Add'
import RemoveIcon from '@mui/icons-material/Remove'
import { Box, IconButton, InputBase } from '@mui/material'
import { useState } from 'react'

/**
 * 수량 고르기 (－ 숫자 ＋). 상품 상세와 장바구니가 같이 쓴다.
 *  - 숫자 칸은 직접 고칠 수도 있다. 칠 때마다가 아니라 칸을 떠나거나 Enter를 누를 때 1~99로 맞춰 onChange를 부른다
 *    (장바구니에서는 onChange마다 서버에 수량 변경을 보내므로, 치는 중간값 "1", "12"가 따로 나가지 않게)
 *  - disabled: 서버에 보내는 중이면 막는다 (빠르게 여러 번 눌러 요청 순서가 뒤바뀌지 않게)
 *  - min·max는 쓰는 화면이 정한다 (장바구니는 cartQuantity.ts의 1~99). 공통 조각이 화면 파일을 가져오지 않게
 */
export default function QuantityStepper({
  value,
  min,
  max,
  onChange,
  disabled = false,
  label = '수량',
}: {
  value: number
  min: number
  max: number
  onChange: (quantity: number) => void
  disabled?: boolean
  label?: string
}) {
  // 입력 중인 글자. 바깥 value가 바뀌면(서버 응답) 다시 맞춘다
  const [text, setText] = useState(String(value))
  const [shownValue, setShownValue] = useState(value)
  if (shownValue !== value) {
    // 렌더 중 상태 맞추기 (React 문서의 "props가 바뀌면 상태 조정" 방식. 효과를 쓰지 않음)
    setShownValue(value)
    setText(String(value))
  }

  function commit() {
    // 빈 칸으로 두고 떠나면 원래 수량으로 되돌린다 (Number('')는 0이라 따로 본다)
    const next = text === '' ? value : clampInt(Number(text), min, max, value)
    setText(String(next))
    if (next !== value) {
      onChange(next)
    }
  }

  return (
    <Box
      role="group"
      aria-label={label}
      sx={{
        display: 'inline-flex',
        alignItems: 'center',
        border: 1,
        borderColor: 'divider',
        borderRadius: 1,
      }}
    >
      <IconButton
        size="small"
        aria-label="수량 줄이기"
        disabled={disabled || value <= min}
        onClick={() => onChange(value - 1)}
      >
        <RemoveIcon fontSize="small" />
      </IconButton>
      <InputBase
        value={text}
        onChange={(event) => setText(event.target.value.replace(/[^0-9]/g, ''))}
        onBlur={commit}
        onKeyDown={(event) => {
          if (event.key === 'Enter') {
            event.preventDefault() // 감싼 form이 있어도 제출되지 않게
            commit()
          }
        }}
        disabled={disabled}
        inputProps={{ inputMode: 'numeric', maxLength: 2, 'aria-label': label, style: { textAlign: 'center' } }}
        sx={{ width: 40 }}
      />
      <IconButton
        size="small"
        aria-label="수량 늘리기"
        disabled={disabled || value >= max}
        onClick={() => onChange(value + 1)}
      >
        <AddIcon fontSize="small" />
      </IconButton>
    </Box>
  )
}

/** min~max 정수로 맞춘다. 숫자가 아니면 fallback */
function clampInt(value: number, min: number, max: number, fallback: number): number {
  if (!Number.isFinite(value)) {
    return fallback
  }
  return Math.min(max, Math.max(min, Math.trunc(value)))
}