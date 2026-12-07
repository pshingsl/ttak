package com.ttak.member.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.member.domain.Member;
import com.ttak.member.dto.MeResponse;
import com.ttak.member.mapper.MemberMapper;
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

    /**
     * 내 정보.
     *
     * @Transactional(readOnly = true): 조회만 하는 메서드 규칙 (conventions.md 6장).
     *   "이 메서드는 아무것도 바꾸지 않는다"를 코드에 적어 두는 의미가 크다. 실수로 UPDATE를 넣으면 MySQL이 거부한다.
     *
     * @param memberId 토큰에서 꺼낸 회원 ID. URL이나 요청 본문에서 받지 않는다 → 남의 정보를 요청할 길이 없다 (NFR-SEC-03)
     */
    @Transactional(readOnly = true)
    public MeResponse getMe(long memberId) {
        // 토큰은 맞는데 회원이 없다: 지금은 회원 행을 지우는 기능이 없어서 생기지 않는다.
        // DB를 다시 만들었는데 예전 토큰이 남아 있는 경우(개발 중) 정도. 다시 로그인하게 401로 보낸다.
        // detail은 로그에만 남는다 (숫자 ID만 넣는 규칙, conventions.md 8장)
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, "memberId=" + memberId));

        // 탈퇴한 회원: 로그인·재발급과 같은 에러 코드 (api.md 4.1, 4.2). 화면은 로그인 화면으로 보낸다
        if (!member.isActive()) {
            throw new BusinessException(ErrorCode.MEMBER_WITHDRAWN, "memberId=" + memberId);
        }

        return MeResponse.from(member);
    }
}