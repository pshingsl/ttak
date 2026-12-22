import { z } from 'zod'

/**
 * 카카오(다음) 우편번호 서비스 (F-1-4 결정: 주소는 검색으로만 채운다).
 *  - 무료, 키 없음. 스크립트는 카카오 권장 주소(kakaocdn.net)에서 실행할 때 받는다.
 *    옛 주소(daumcdn.net)는 카카오가 리소스 제공을 끝내는 중이라 쓰지 않는다
 *  - npm 라이브러리를 더하지 않고 스크립트 태그 하나만 넣는다 (react-daum-postcode 같은 감싸개도 결국 같은 스크립트를 넣음)
 *  - 검색 결과는 외부에서 온 값이라 unknown으로 받아 zod로 확인한다 (conventions.md 14장)
 *  - 검색 화면은 카카오 페이지(iframe)라 사용자가 친 검색어는 우리 서버로 오지 않는다
 */

export const POSTCODE_SCRIPT_URL = 'https://t1.kakaocdn.net/mapjsapi/bundle/postcode/prod/postcode.v2.js'
const LOAD_TIMEOUT_MS = 10_000

/** 우편번호 서비스가 window.daum.Postcode로 주는 생성자 (필요한 부분만) */
interface PostcodeOptions {
  oncomplete: (data: unknown) => void
  width?: string | number
  height?: string | number
}
interface PostcodeInstance {
  embed: (element: HTMLElement) => void
}
type PostcodeConstructor = new (options: PostcodeOptions) => PostcodeInstance

declare global {
  interface Window {
    daum?: { Postcode?: PostcodeConstructor }
  }
}

/** 고른 주소에서 쓰는 값 (우편번호 서비스 응답의 일부) */
const postcodeResultSchema = z.object({
  zonecode: z.string(),
  roadAddress: z.string(),
  jibunAddress: z.string(),
  /** 사용자가 고른 주소 종류: R 도로명, J 지번 */
  userSelectedType: z.enum(['R', 'J']),
  /** 법정동 이름 (예: 역삼동) */
  bname: z.string(),
  buildingName: z.string(),
  /** 공동주택이면 Y */
  apartment: z.enum(['Y', 'N']),
})

export interface AddressSelection {
  zipCode: string
  address: string
}

/**
 * 검색 결과 → 우리 배송지 값. 카카오 안내 예시와 같은 규칙:
 * 도로명 주소면 끝에 "(법정동, 공동주택 이름)"을 붙여 택배 기사가 찾기 쉽게 한다. 지번 주소는 그대로.
 * 모양이 다르면 null (스크립트가 바뀌었을 때 엉뚱한 값을 넣지 않게)
 */
export function toAddressSelection(data: unknown): AddressSelection | null {
  const parsed = postcodeResultSchema.safeParse(data)
  if (!parsed.success) {
    return null
  }
  const r = parsed.data
  if (r.userSelectedType === 'J') {
    return { zipCode: r.zonecode, address: r.jibunAddress }
  }
  const extras: string[] = []
  if (r.bname !== '' && /[동로가]$/.test(r.bname)) {
    extras.push(r.bname)
  }
  if (r.buildingName !== '' && r.apartment === 'Y') {
    extras.push(r.buildingName)
  }
  const extra = extras.length > 0 ? ` (${extras.join(', ')})` : ''
  return { zipCode: r.zonecode, address: `${r.roadAddress}${extra}` }
}

let loading: Promise<PostcodeConstructor> | null = null

/** 스크립트를 한 번만 넣고, 다 받으면 생성자를 돌려준다. 실패하면 다음에 다시 시도할 수 있게 지운다 */
export function loadPostcode(): Promise<PostcodeConstructor> {
  const ready = window.daum?.Postcode
  if (ready) {
    return Promise.resolve(ready)
  }
  if (loading === null) {
    loading = new Promise<PostcodeConstructor>((resolve, reject) => {
      const script = document.createElement('script')
      script.src = POSTCODE_SCRIPT_URL
      script.async = true
      const timer = setTimeout(() => reject(new Error('postcode script timeout')), LOAD_TIMEOUT_MS)
      script.onload = () => {
        clearTimeout(timer)
        const loaded = window.daum?.Postcode
        if (loaded) {
          resolve(loaded)
        } else {
          reject(new Error('postcode script loaded without daum.Postcode'))
        }
      }
      script.onerror = () => {
        clearTimeout(timer)
        reject(new Error('postcode script failed'))
      }
      document.head.appendChild(script)
    }).catch((e: unknown) => {
      loading = null
      throw e
    })
  }
  return loading
}

/** element 안에 검색 화면을 넣는다. 사용자가 주소를 고르면 onSelect (모양이 다르면 onError) */
export async function embedPostcode(
  element: HTMLElement,
  onSelect: (selection: AddressSelection) => void,
  onError: () => void,
): Promise<void> {
  const Postcode = await loadPostcode()
  new Postcode({
    oncomplete: (data) => {
      const selection = toAddressSelection(data)
      if (selection) {
        onSelect(selection)
      } else {
        onError()
      }
    },
    width: '100%',
    height: '100%',
  }).embed(element)
}