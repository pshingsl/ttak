package com.ttak.member.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.member.domain.Member;
import com.ttak.member.dto.MeResponse;
import com.ttak.member.mapper.MemberMapper;
import com.ttak.seller.domain.Seller;
import com.ttak.seller.domain.SellerStatus;
import com.ttak.seller.mapper.SellerMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 회원 정보 (api.md 4.2-1).
 *
 * [토큰이 유효한데도 DB를 다시 보는 이유] (A-01과 같은 생각)
 * Access Token은 발급한 뒤에는 서버가 거둘 수 없다. 토큰이 살아 있는 30분 동안 회원이 탈퇴할 수도 있다.
 * 그래서 "지금" 회원 상태는 토큰이 아니라 DB에서 본다. member_id(기본 키)로 찾는 조회 한 번이라 비용은 작다.
 */
@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberMapper memberMapper;
    private final SellerMapper sellerMapper;

    /**
     * 내 정보.
     * 회원과 판매자를 따로 조회한다 (조회 2번, 둘 다 유니크 인덱스).
     * JOIN 하나로 줄일 수도 있지만, member 매퍼가 seller 테이블을 알게 되는 게 더 비싸다 (7-6 약점 2).
     */
    @Transactional(readOnly = true)
    public MeResponse getMe(long memberId) {
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "memberId=" + memberId));

        if (!member.isActive()) {
            throw new BusinessException(ErrorCode.MEMBER_WITHDRAWN, "memberId=" + memberId);
        }

        // 판매자 행이 없으면 null (신청한 적 없음)
        SellerStatus sellerStatus = sellerMapper.findByMemberId(memberId)
                .map(Seller::getStatus)
                .orElse(null);

        return MeResponse.of(member, sellerStatus);
    }
}