import { describe, expect, it } from 'vitest'
import { toAddressSelection } from './kakaoPostcode'

/** 우편번호 서비스 응답 모양 (필요한 칸만). 주소는 가짜 */
const base = {
  zonecode: '01234',
  roadAddress: '서울 테스트구 가짜로 1',
  jibunAddress: '서울 테스트구 가짜동 123',
  userSelectedType: 'R',
  bname: '가짜동',
  buildingName: '테스트아파트',
  apartment: 'Y',
  address: '서울 테스트구 가짜로 1', // 쓰지 않는 칸도 섞여 온다
}

describe('toAddressSelection (우편번호 검색 결과 → 배송지)', () => {
  it('도로명: 끝에 (법정동, 공동주택 이름)을 붙인다', () => {
    expect(toAddressSelection(base)).toEqual({ zipCode: '01234', address: '서울 테스트구 가짜로 1 (가짜동, 테스트아파트)' })
  })

  it('공동주택이 아니면 건물 이름은 붙이지 않는다', () => {
    expect(toAddressSelection({ ...base, apartment: 'N' })?.address).toBe('서울 테스트구 가짜로 1 (가짜동)')
  })

  it('지번 주소를 고르면 지번 그대로', () => {
    expect(toAddressSelection({ ...base, userSelectedType: 'J' })).toEqual({ zipCode: '01234', address: '서울 테스트구 가짜동 123' })
  })

  it('모양이 다르면(스크립트가 바뀜) null', () => {
    expect(toAddressSelection({ zonecode: 1234 })).toBeNull()
    expect(toAddressSelection(null)).toBeNull()
  })
})