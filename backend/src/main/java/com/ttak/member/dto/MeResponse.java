package com.ttak.member.dto;

import com.ttak.member.domain.Member;

/**
 * 내 정보 응답 (api.md 4.2-1, GET /api/me).
 *
 * [Member를 그대로 돌려주지 않는 이유] (conventions.md 9장)
 * Member에는 passwordHash가 있고 getter가 public이다. 그대로 돌려주면 Jackson이 JSON에 해시를 넣는다.
 * 그래서 화면에 필요한 값만 골라 담는다. "넣을 것을 고르는" 방식이라, Member에 필드가 늘어도 응답에는 저절로 들어가지 않는다.
 *
 * @param loginId 아이디로 가입한 회원의 아이디. 카카오로 가입한 회원(P2)은 null이다
 *
 * isSeller, sellerStatus는 #7에서 판매자 테이블을 만들 때 추가한다 (api.md 1.2).
 */
public record MeResponse(long memberId, String loginId, String nickname) {

    /** Member에서 필요한 값만 꺼낸다. 변환 코드를 여기 한 곳에 둔다. */
    public static MeResponse from(Member member) {
        return new MeResponse(member.getMemberId(), member.getLoginId(), member.getNickname());
    }
}