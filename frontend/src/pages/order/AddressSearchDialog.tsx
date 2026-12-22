import { Alert, Box, Button, Dialog, DialogActions, DialogContent, DialogTitle } from '@mui/material'
import { useEffect, useEffectEvent, useState } from 'react'
import { embedPostcode, type AddressSelection } from './kakaoPostcode'

/**
 * 우편번호 검색 창 (F-1-4 결정). 카카오 검색 화면을 이 창 안에 넣는다(embed).
 * 팝업 창 방식은 휴대폰 브라우저에서 막히거나 탭이 바뀌어서, 같은 화면 안의 창으로 띄운다.
 * 스크립트를 못 받으면(광고 차단·네트워크) 안내하고 다시 시도할 수 있게 한다.
 */
export default function AddressSearchDialog({
  open,
  onClose,
  onSelect,
}: {
  open: boolean
  onClose: () => void
  onSelect: (selection: AddressSelection) => void
}) {
  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="sm" aria-labelledby="address-search-title">
      <DialogTitle id="address-search-title">주소 검색</DialogTitle>
      {/* 열 때마다 새로 그린다 (지난번 실패·검색 화면을 남기지 않게) */}
      {open && <PostcodeArea onSelect={onSelect} />}
      <DialogActions>
        <Button onClick={onClose}>닫기</Button>
      </DialogActions>
    </Dialog>
  )
}

function PostcodeArea({ onSelect }: { onSelect: (selection: AddressSelection) => void }) {
  // 검색 화면을 넣을 칸. 창이 열리는 애니메이션 뒤에 칸이 생기므로 ref 대신 상태로 받는다
  const [container, setContainer] = useState<HTMLDivElement | null>(null)
  const [failed, setFailed] = useState(false)
  const [attempt, setAttempt] = useState(0)
  // 고른 뒤 부르는 함수는 효과를 다시 돌릴 이유가 아니다 (부모가 그릴 때마다 새로 만들어도 검색 화면을 다시 넣지 않게)
  const select = useEffectEvent((selection: AddressSelection) => onSelect(selection))

  useEffect(() => {
    if (container === null) {
      return
    }
    let active = true
    embedPostcode(
      container,
      (selection) => {
        if (active) {
          select(selection)
        }
      },
      () => {
        if (active) {
          setFailed(true)
        }
      },
    ).catch(() => {
      if (active) {
        setFailed(true)
      }
    })
    return () => {
      active = false
      container.replaceChildren() // 넣었던 검색 화면을 치운다
    }
  }, [container, attempt])

  return (
    <DialogContent sx={{ p: 0 }}>
      {failed ? (
        <Alert
          severity="error"
          sx={{ m: 2 }}
          action={
            <Button
              color="inherit"
              size="small"
              onClick={() => {
                setFailed(false)
                setAttempt((count) => count + 1)
              }}
            >
              다시 시도
            </Button>
          }
        >
          주소 검색을 불러오지 못했습니다. 광고 차단 기능이 켜져 있다면 끄고 다시 시도해 주세요.
        </Alert>
      ) : (
        <Box ref={setContainer} data-testid="postcode-area" sx={{ height: 460, width: '100%' }} />
      )}
    </DialogContent>
  )
}