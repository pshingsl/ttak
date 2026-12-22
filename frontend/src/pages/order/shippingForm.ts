import type { ShippingAddressInput } from '../../api/orders'

/**
 * 배송지 입력 규칙 (api.md 4.7, 2026-12-23 결정). 서버 규칙과 **똑같이** 맞춘다 (백엔드 ShippingAddress의 정규식).
 * 서버 규칙이 바뀌면 여기와 shippingForm.test.ts, 백엔드 ShippingAddressRequestTest를 같이 바꾼다.
 *
 *  - 받는 분: 한글(완성된 글자)·영문·공백 2~50자. 숫자·특수문자는 **치는 즉시** 칸 아래에 알린다 (글자는 지우지 않음).
 *            한글은 "ㅎ → 호 → 홍"처럼 조합하며 들어오므로, 치는 도중에 글자를 걸러 내면 조합이 깨진다
 *  - 연락처: 숫자만 들어가고(다른 글자는 칠 때 버림) 자동으로 하이픈을 넣는다. 국내 번호 형식만 통과
 *  - 우편번호·주소: 우편번호 검색 결과로만 채운다 (AddressSearchDialog). 직접 고칠 수 없다
 *
 * [개인정보] 이름·전화번호·주소는 화면 상태에만 두고 저장소·주소창·콘솔에 남기지 않는다 (conventions.md 10장)
 */

export type ShippingField = 'receiver' | 'phone' | 'zipCode' | 'address' | 'addressDetail'
export type ShippingValues = Record<ShippingField, string>
export type ShippingErrors = Partial<Record<ShippingField, string>>

export const EMPTY_SHIPPING: ShippingValues = { receiver: '', phone: '', zipCode: '', address: '', addressDetail: '' }

export const RECEIVER_MAX = 50
export const ADDRESS_MAX = 200
/** 하이픈을 뺀 연락처 최대 자릿수 (휴대폰 010-0000-0000) */
export const PHONE_MAX_DIGITS = 11
/** 하이픈까지 넣은 최대 길이 */
export const PHONE_MAX_LENGTH = 13

/** 받는 분 최종 규칙 (백엔드 ShippingAddress.RECEIVER_REGEX와 같음) */
const RECEIVER_PATTERN = /^[가-힣A-Za-z ]{2,50}$/
/**
 * 치는 도중에 바로 알릴 글자: 한글(조합 중인 자음·모음 포함)·영문·공백이 **아닌** 글자.
 * 조합 중인 자음·모음은 브라우저에 따라 두 영역(ㄱ-ㅎㅏ-ㅣ, U+1100~11FF)으로 들어와서 둘 다 허용한다
 */
const RECEIVER_INVALID_CHAR = /[^가-힣ㄱ-ㅎㅏ-ㅣ\u1100-\u11FFA-Za-z ]/

/** 연락처 국내 형식 (백엔드 ShippingAddress.PHONE_REGEX와 같음) */
const PHONE_PATTERN = /^(010[0-9]{8}|01[16789][0-9]{7,8}|02[0-9]{7,8}|0(3[1-3]|4[1-4]|5[1-5]|6[1-4])[0-9]{7,8}|070[0-9]{8})$/

/** 우편번호: 국가기초구역번호 5자리, 첫 자리 0~6 (백엔드 ShippingAddress.ZIP_CODE_REGEX와 같음) */
const ZIP_CODE_PATTERN = /^[0-6][0-9]{4}$/

export const RECEIVER_INVALID_MESSAGE = '한글 또는 영문으로 입력해 주세요 (숫자·특수문자는 쓸 수 없어요)'
export const ADDRESS_REQUIRED_MESSAGE = '주소 검색으로 주소를 골라 주세요'

/** 치는 즉시 보여줄 받는 분 오류. 없으면 null (최종 검사는 checkShipping) */
export function liveReceiverError(value: string): string | null {
  return RECEIVER_INVALID_CHAR.test(value) ? RECEIVER_INVALID_MESSAGE : null
}

/** 연락처에서 숫자만 남긴다 (하이픈·공백·글자 모두 버림) */
export function phoneDigits(value: string): string {
  return value.replace(/[^0-9]/g, '')
}

/**
 * 연락처 자동 하이픈. 치는 대로 바로 맞춘다.
 *  서울(02): 02-123-4567(9자리), 02-1234-5678(10자리). 02는 10자리까지만
 *  그 밖:    031-123-4567(10자리), 010-1234-5678(11자리)
 */
export function formatPhone(value: string): string {
  const seoul = phoneDigits(value).startsWith('02')
  const d = phoneDigits(value).slice(0, seoul ? 10 : PHONE_MAX_DIGITS)
  if (seoul) {
    if (d.length <= 2) return d
    if (d.length <= 5) return `${d.slice(0, 2)}-${d.slice(2)}`
    if (d.length <= 9) return `${d.slice(0, 2)}-${d.slice(2, 5)}-${d.slice(5)}`
    return `${d.slice(0, 2)}-${d.slice(2, 6)}-${d.slice(6)}`
  }
  if (d.length <= 3) return d
  if (d.length <= 6) return `${d.slice(0, 3)}-${d.slice(3)}`
  if (d.length <= 10) return `${d.slice(0, 3)}-${d.slice(3, 6)}-${d.slice(6)}`
  return `${d.slice(0, 3)}-${d.slice(3, 7)}-${d.slice(7)}`
}

/** 칸별 오류 문장 (결제하기를 누를 때·칸을 떠날 때). 맞으면 그 칸은 없음 */
export function checkShipping(values: ShippingValues): ShippingErrors {
  const errors: ShippingErrors = {}

  const receiver = values.receiver.trim()
  if (receiver === '') {
    errors.receiver = '받는 분 이름을 입력해 주세요'
  } else if (liveReceiverError(receiver) !== null) {
    errors.receiver = RECEIVER_INVALID_MESSAGE
  } else if (!RECEIVER_PATTERN.test(receiver)) {
    // 1자, 51자 이상, 조합이 덜 된 자음·모음("ㅎㄱㄷ")
    errors.receiver = '이름을 한글 또는 영문 2~50자로 입력해 주세요'
  }

  const phone = phoneDigits(values.phone)
  if (phone === '') {
    errors.phone = '연락처를 입력해 주세요'
  } else if (!PHONE_PATTERN.test(phone)) {
    errors.phone = '올바른 전화번호가 아닙니다 (휴대폰, 지역번호, 070)'
  }

  // 우편번호와 주소는 검색으로 함께 채워지므로 한 문장으로 알린다 (주소 칸 아래)
  if (!ZIP_CODE_PATTERN.test(values.zipCode) || values.address.trim() === '') {
    errors.address = ADDRESS_REQUIRED_MESSAGE
  } else if (values.address.trim().length > ADDRESS_MAX) {
    errors.address = `${ADDRESS_MAX}자 이하로 입력해 주세요`
  }

  if (values.addressDetail.trim().length > ADDRESS_MAX) {
    errors.addressDetail = `${ADDRESS_MAX}자 이하로 입력해 주세요`
  }
  return errors
}

/** 서버에 보낼 값. 공백을 지우고, 연락처는 숫자만, 상세 주소가 비었으면 null (서버도 "없음"으로 저장) */
export function toShippingInput(values: ShippingValues): ShippingAddressInput {
  const detail = values.addressDetail.trim()
  return {
    receiver: values.receiver.trim(),
    phone: phoneDigits(values.phone),
    zipCode: values.zipCode.trim(),
    address: values.address.trim(),
    addressDetail: detail === '' ? null : detail,
  }
}