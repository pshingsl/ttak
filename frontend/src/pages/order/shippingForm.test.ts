import { describe, expect, it } from 'vitest'
import {
  ADDRESS_REQUIRED_MESSAGE,
  checkShipping,
  EMPTY_SHIPPING,
  formatPhone,
  liveReceiverError,
  RECEIVER_INVALID_MESSAGE,
  toShippingInput,
} from './shippingForm'

/**
 * 배송지 규칙 (api.md 4.7). 백엔드 ShippingAddressRequestTest와 **같은 예시**를 쓴다 (한쪽을 바꾸면 다른 쪽도).
 * 값은 모두 가짜 (conventions.md 16장)
 */
const valid = {
  receiver: '홍길동',
  phone: '010-0000-0000',
  zipCode: '01234',
  address: '서울시 테스트구 가짜로 1',
  addressDetail: '101호',
}

describe('받는 분 (한글·영문·공백 2~50자)', () => {
  it.each(['홍길동', 'John Smith', '남궁 민수', 'Li'])('통과: %s', (receiver) => {
    expect(checkShipping({ ...valid, receiver }).receiver).toBeUndefined()
  })

  it.each(['홍길동2', '1234', '홍길동(회사)', 'hong@test'])('숫자·특수문자는 치는 즉시 알림: %s', (receiver) => {
    expect(liveReceiverError(receiver)).toBe(RECEIVER_INVALID_MESSAGE)
    expect(checkShipping({ ...valid, receiver }).receiver).toBe(RECEIVER_INVALID_MESSAGE)
  })

  it('조합 중인 자음·모음은 치는 도중엔 알리지 않고, 최종 검사에서 막는다', () => {
    expect(liveReceiverError('ㅎ')).toBeNull()
    expect(liveReceiverError('호')).toBeNull()
    expect(checkShipping({ ...valid, receiver: 'ㅎㄱㄷ' }).receiver).toBeDefined()
  })

  it('1자·51자·빈 칸은 막는다', () => {
    expect(checkShipping({ ...valid, receiver: '홍' }).receiver).toBeDefined()
    expect(checkShipping({ ...valid, receiver: '가'.repeat(51) }).receiver).toBeDefined()
    expect(checkShipping({ ...valid, receiver: '  ' }).receiver).toBe('받는 분 이름을 입력해 주세요')
  })
})

describe('formatPhone (숫자만, 자동 하이픈)', () => {
  it.each([
    ['01012345678', '010-1234-5678'],
    ['0101234567', '010-123-4567'],
    ['010123', '010-123'],
    ['010', '010'],
    ['021234567', '02-123-4567'],
    ['0212345678', '02-1234-5678'],
    ['02123', '02-123'],
    ['0311234567', '031-123-4567'],
  ])('%s → %s', (input, expected) => {
    expect(formatPhone(input)).toBe(expected)
  })

  it('글자·기호는 버리고 숫자만 남긴다', () => {
    expect(formatPhone('010-abcd-12가34')).toBe('010-123-4')
  })

  it('11자리(서울 02는 10자리)를 넘으면 더 받지 않는다', () => {
    expect(formatPhone('010123456789999')).toBe('010-1234-5678')
    expect(formatPhone('02123456789')).toBe('02-1234-5678')
  })
})

describe('연락처 형식 (백엔드와 같은 예시)', () => {
  it.each(['010-0000-0000', '011-000-0000', '019-0000-0000', '02-000-0000', '02-0000-0000', '031-000-0000', '064-0000-0000', '070-0000-0000'])(
    '통과: %s',
    (phone) => {
      expect(checkShipping({ ...valid, phone }).phone).toBeUndefined()
    },
  )

  it.each(['010-000-0000', '02-00-0000', '030-000-0000', '080-000-0000', '12345678901'])('거절: %s', (phone) => {
    expect(checkShipping({ ...valid, phone }).phone).toBeDefined()
  })
})

describe('우편번호·주소 (검색으로만 채움)', () => {
  it('비었거나 우편번호가 형식에 맞지 않으면 주소 칸에 "주소 검색" 안내 하나', () => {
    expect(checkShipping({ ...valid, zipCode: '', address: '' }).address).toBe(ADDRESS_REQUIRED_MESSAGE)
    expect(checkShipping({ ...valid, zipCode: '70000' }).address).toBe(ADDRESS_REQUIRED_MESSAGE)
    expect(checkShipping({ ...valid, zipCode: '1234' }).address).toBe(ADDRESS_REQUIRED_MESSAGE)
    expect(checkShipping({ ...valid }).zipCode).toBeUndefined()
  })

  it('빈 배송지는 받는 분·연락처·주소 세 칸 오류 (상세 주소는 선택)', () => {
    expect(Object.keys(checkShipping(EMPTY_SHIPPING)).sort()).toEqual(['address', 'phone', 'receiver'])
  })

  it('상세 주소 200자 초과는 막는다', () => {
    expect(checkShipping({ ...valid, addressDetail: '가'.repeat(201) }).addressDetail).toBeDefined()
  })
})

describe('toShippingInput (서버에 보낼 값)', () => {
  it('공백을 지우고, 연락처는 숫자만, 빈 상세 주소는 null', () => {
    expect(toShippingInput({ ...valid, receiver: ' 홍길동 ', addressDetail: '   ' })).toEqual({
      receiver: '홍길동',
      phone: '01000000000',
      zipCode: '01234',
      address: '서울시 테스트구 가짜로 1',
      addressDetail: null,
    })
  })
})