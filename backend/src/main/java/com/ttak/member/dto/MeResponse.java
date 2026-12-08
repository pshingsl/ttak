package com.ttak.member.dto;

import com.ttak.member.domain.Member;
import com.ttak.seller.domain.SellerStatus;

/**
 * 내 정보 응답 (api.md 4.2-1, GET /api/me).
 *
 * [Member를 그대로 돌려주지 않는 이유] (conventions.md 9장)
 * Member에는 passwordHash가 있고 getter가 public이다. 그대로 돌려주면 Jackson이 JSON에 해시를 넣는다.
 * 그래서 화면에 필요한 값만 골라 담는다.
 *
 * [판매자 여부] (api.md 1.2, A-01, 7-6)
 * 토큰에는 판매자 여부가 없다. 화면은 이 응답으로 판매자 메뉴를 보여줄지 정한다.
 * isSeller = 승인된 판매자인가. SellerAccessInterceptor가 /api/seller/**를 통과시키는 조건과 같다.
 *   → isSeller가 true인데 판매자 API가 403인 일, 또는 그 반대가 생기지 않는다.
 *
 * @param loginId      아이디로 가입한 회원의 아이디. 카카오로 가입한 회원(P2)은 null
 * @param isSeller     승인된 판매자면 true. 대기·반려·중지·탈퇴·신청 안 함은 false
 * @param sellerStatus 판매자 상태 (PENDING, APPROVED, REJECTED...). 신청한 적 없으면 null
 */
public record MeResponse(long memberId, String loginId, String nickname, boolean isSeller, String sellerStatus) {

    /**
     * @param sellerStatus 판매자 행이 없으면 null
     */
    public static MeResponse of(Member member, SellerStatus sellerStatus) {
        return new MeResponse(
                member.getMemberId(),
                member.getLoginId(),
                member.getNickname(),
                sellerStatus == SellerStatus.APPROVED,
                sellerStatus == null ? null : sellerStatus.name());
    }
}