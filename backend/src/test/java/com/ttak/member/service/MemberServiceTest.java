package com.ttak.member.service;

import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.member.domain.Member;
import com.ttak.member.dto.MeResponse;
import com.ttak.member.mapper.MemberMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {

    @Mock private MemberMapper memberMapper;

    /** @InjectMocks: 위의 @Mock들을 생성자에 넣어서 MemberService를 만들어 준다 */
    @InjectMocks private MemberService memberService;

    @Test
    @DisplayName("[API 4.2-1] 정상 회원이면 아이디와 닉네임을 돌려준다")
    void returnsMe() {
        // DB에서 읽은 회원처럼 memberId까지 있는 Member가 필요하다.
        // Member.signUpWithLoginId()로 만들면 아직 저장 전이라 memberId가 null이고,
        // MeResponse의 long memberId에 null을 넣다가 NullPointerException이 난다 (언박싱).
        // 그래서 mock으로 "DB에서 읽어 온 회원"을 흉내 낸다.
        Member member = mock(Member.class);
        given(member.isActive()).willReturn(true);
        given(member.getMemberId()).willReturn(1L);
        given(member.getLoginId()).willReturn("metest01");
        given(member.getNickname()).willReturn("내정보테스트");
        given(memberMapper.findById(1L)).willReturn(Optional.of(member));

        MeResponse me = memberService.getMe(1L);

        assertThat(me.memberId()).isEqualTo(1L);
        assertThat(me.loginId()).isEqualTo("metest01");
        assertThat(me.nickname()).isEqualTo("내정보테스트");
    }

    @Test
    @DisplayName("[API 4.2-1] 탈퇴한 회원은 토큰이 살아 있어도 MEMBER_WITHDRAWN")
    void withdrawnMemberIsRejected() {
        // Member는 탈퇴 상태로 만드는 생성 메서드가 아직 없다(탈퇴 기능은 P3). 그래서 mock으로 "탈퇴함"만 흉내 낸다
        Member withdrawn = mock(Member.class);
        given(withdrawn.isActive()).willReturn(false);
        given(memberMapper.findById(1L)).willReturn(Optional.of(withdrawn));

        assertThatThrownBy(() -> memberService.getMe(1L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.MEMBER_WITHDRAWN);
    }

    @Test
    @DisplayName("[API 4.2-1] 토큰의 회원이 DB에 없으면 UNAUTHORIZED (다시 로그인)")
    void missingMemberIsUnauthorized() {
        given(memberMapper.findById(999L)).willReturn(Optional.empty());

        assertThatThrownBy(() -> memberService.getMe(999L))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.UNAUTHORIZED);
    }
}