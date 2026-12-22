import ImageNotSupportedOutlinedIcon from '@mui/icons-material/ImageNotSupportedOutlined'
import { Box } from '@mui/material'
import { useState } from 'react'

/**
 * 상품 대표 이미지. 정사각형 칸에 맞춰 보여준다.
 *  - url이 null(이미지를 안 올림)이거나 불러오기에 실패하면 회색 칸과 아이콘을 보여준다 (빈 칸이나 깨진 그림 대신)
 *  - 주소는 서버가 준 /images/... 그대로 쓴다. 개발 중에는 Vite 프록시가 백엔드로 넘긴다 (vite.config.ts)
 *  - loading="lazy": 화면에 보일 때 불러온다 (목록 20개를 한꺼번에 받지 않음)
 */
export default function ProductImage({ url, alt }: { url: string | null; alt: string }) {
  // 실패한 "주소"를 기억한다. 같은 칸에 다른 상품이 오면(페이지 넘김) 새 주소는 다시 시도한다
  const [failedUrl, setFailedUrl] = useState<string | null>(null)
  const showImage = url !== null && failedUrl !== url

  return (
    <Box
      sx={{
        aspectRatio: '1 / 1',
        width: '100%',
        bgcolor: 'grey.100',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        overflow: 'hidden',
      }}
    >
      {showImage ? (
        <Box
          component="img"
          src={url}
          alt={alt}
          loading="lazy"
          onError={() => setFailedUrl(url)}
          sx={{ width: '100%', height: '100%', objectFit: 'cover' }}
        />
      ) : (
        <ImageNotSupportedOutlinedIcon sx={{ color: 'grey.400', fontSize: 48 }} aria-label="이미지 없음" />
      )}
    </Box>
  )
}