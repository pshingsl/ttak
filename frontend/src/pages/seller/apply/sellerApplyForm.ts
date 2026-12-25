import type { SellerApplicationInput } from '../../../api/sellerApplication'

/**
 * 판매자 신청 입력 규칙 (api.md 4.3). 서버 규칙과 **똑같이** 맞춘다 (백엔드 SellerApplicationRequest, Seller, AccountNumber).
 * 서버 규칙이 바뀌면 여기와 sellerApplyForm.test.ts를 같이 바꾼다.
 *
 *  - 사업자번호: 숫자만 들어가고(다른 글자는 칠 때 버림) 123-45-67890 모양으로 하이픈을 넣는다. 보낼 때는 숫자 10자리
 *  - 상호: 앞뒤 공백을 지우고 1~100자
 *  - 은행: 주요 은행 목록에서 고른다 (F-2-1 결정). 서버는 숫자 3자리만 보고, 실제 있는 은행인지는 확인하지 않는다
 *  - 계좌번호: 숫자만, 10~16자리. 은행마다 하이픈 위치가 달라서 하이픈은 넣지 않는다
 *  - 예금주: 앞뒤 공백을 지우고 1~50자
 *
 * [개인정보] 계좌번호는 화면 상태에만 둔다. 저장소·주소창·콘솔에 남기지 않는다 (conventions.md 10장)
 */

export type ApplyField = 'businessNumber' | 'businessName' | 'bankCode' | 'accountNumber' | 'accountHolder'
export type ApplyValues = Record<ApplyField, string>
export type ApplyErrors = Partial<Record<ApplyField, string>>

export const EMPTY_APPLY: ApplyValues = { businessNumber: '', businessName: '', bankCode: '', accountNumber: '', accountHolder: '' }

export const BUSINESS_NAME_MAX = 100
export const ACCOUNT_HOLDER_MAX = 50
export const BUSINESS_NUMBER_DIGITS = 10
/** 하이픈까지 넣은 사업자번호 길이 (123-45-67890) */
export const BUSINESS_NUMBER_LENGTH = 12
export const ACCOUNT_NUMBER_MIN = 10
export const ACCOUNT_NUMBER_MAX = 16

/**
 * 주요 은행 (금융결제원 은행 코드, F-2-1 결정). 화면 표시용 목록이라 화면 코드에 둔다.
 * 서버는 숫자 3자리만 확인하므로, 목록에 은행을 더해도 서버는 고칠 필요가 없다
 */
export const BANKS: readonly { code: string; name: string }[] = [
  { code: '004', name: 'KB국민은행' },
  { code: '088', name: '신한은행' },
  { code: '020', name: '우리은행' },
  { code: '081', name: '하나은행' },
  { code: '011', name: 'NH농협은행' },
  { code: '003', name: 'IBK기업은행' },
  { code: '090', name: '카카오뱅크' },
  { code: '092', name: '토스뱅크' },
  { code: '089', name: '케이뱅크' },
  { code: '002', name: 'KDB산업은행' },
  { code: '023', name: 'SC제일은행' },
  { code: '027', name: '한국씨티은행' },
  { code: '007', name: '수협은행' },
  { code: '031', name: 'iM뱅크(대구)' },
  { code: '032', name: '부산은행' },
  { code: '039', name: '경남은행' },
  { code: '034', name: '광주은행' },
  { code: '037', name: '전북은행' },
  { code: '035', name: '제주은행' },
  { code: '045', name: '새마을금고' },
  { code: '048', name: '신협' },
  { code: '071', name: '우체국' },
]

/** 은행 이름. 목록에 없는 코드(예전에 다른 방법으로 넣은 값)는 코드를 그대로 보여준다 */
export function bankName(code: string): string {
  return BANKS.find((bank) => bank.code === code)?.name ?? `은행 코드 ${code}`
}

/** 숫자만 남긴다 (하이픈·공백·글자 모두 버림) */
export function digitsOnly(value: string): string {
  return value.replace(/[^0-9]/g, '')
}

/** 사업자번호 자동 하이픈: 123 → 123-45 → 123-45-67890. 10자리에서 멈춘다 */
export function formatBusinessNumber(value: string): string {
  const d = digitsOnly(value).slice(0, BUSINESS_NUMBER_DIGITS)
  if (d.length <= 3) return d
  if (d.length <= 5) return `${d.slice(0, 3)}-${d.slice(3)}`
  return `${d.slice(0, 3)}-${d.slice(3, 5)}-${d.slice(5)}`
}

/** 계좌번호: 숫자만, 16자리에서 멈춘다 */
export function formatAccountNumber(value: string): string {
  return digitsOnly(value).slice(0, ACCOUNT_NUMBER_MAX)
}

/** 칸별 오류 문장 (신청을 누를 때·칸을 떠날 때). 맞으면 그 칸은 없음 */
export function checkApply(values: ApplyValues): ApplyErrors {
  const errors: ApplyErrors = {}

  if (digitsOnly(values.businessNumber).length !== BUSINESS_NUMBER_DIGITS) {
    errors.businessNumber = '사업자등록번호 10자리를 입력해 주세요'
  }

  const businessName = values.businessName.trim()
  if (businessName === '') {
    errors.businessName = '상호를 입력해 주세요'
  } else if (businessName.length > BUSINESS_NAME_MAX) {
    errors.businessName = `상호는 ${BUSINESS_NAME_MAX}자 이하로 입력해 주세요`
  }

  if (!/^[0-9]{3}$/.test(values.bankCode)) {
    errors.bankCode = '은행을 골라 주세요'
  }

  const accountDigits = digitsOnly(values.accountNumber).length
  if (accountDigits < ACCOUNT_NUMBER_MIN || accountDigits > ACCOUNT_NUMBER_MAX) {
    errors.accountNumber = `계좌번호를 숫자 ${ACCOUNT_NUMBER_MIN}~${ACCOUNT_NUMBER_MAX}자리로 입력해 주세요`
  }

  const holder = values.accountHolder.trim()
  if (holder === '') {
    errors.accountHolder = '예금주를 입력해 주세요'
  } else if (holder.length > ACCOUNT_HOLDER_MAX) {
    errors.accountHolder = `예금주는 ${ACCOUNT_HOLDER_MAX}자 이하로 입력해 주세요`
  }

  return errors
}

/** 서버로 보낼 값 (숫자만, 앞뒤 공백 제거) */
export function toApplicationInput(values: ApplyValues): SellerApplicationInput {
  return {
    businessNumber: digitsOnly(values.businessNumber),
    businessName: values.businessName.trim(),
    account: {
      bankCode: values.bankCode,
      accountNumber: digitsOnly(values.accountNumber),
      accountHolder: values.accountHolder.trim(),
    },
  }
}

/** 서버 오류의 칸 이름(api.md 4.3: account.accountNumber 등)을 화면 칸으로. 모르는 칸이면 null */
export function fieldOfServer(field: string): ApplyField | null {
  switch (field) {
    case 'businessNumber':
    case 'businessName':
      return field
    case 'account.bankCode':
      return 'bankCode'
    case 'account.accountNumber':
      return 'accountNumber'
    case 'account.accountHolder':
      return 'accountHolder'
    default:
      return null
  }
}