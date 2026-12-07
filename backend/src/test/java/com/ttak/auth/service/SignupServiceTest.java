package com.ttak.auth.service;

import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.dto.SignupResponse;
import com.ttak.common.exception.BusinessException;
import com.ttak.common.exception.ErrorCode;
import com.ttak.common.time.TestClock;
import com.ttak.member.domain.Member;
import com.ttak.member.mapper.MemberMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.LocalDateTime;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * SignupService 단위 테스트. DB 대신 가짜 매퍼(Mock)를 써서, 매퍼가 무엇을 돌려줄지 테스트가 정한다.
 *
 * [Mockito 기초]
 * @Mock: 진짜 구현 없이 "부르면 내가 정한 값을 돌려주는" 가짜 객체를 만든다.
 * given(가짜.메서드(...)).willReturn(값): 이 메서드를 부르면 이 값을 돌려줘라.
 * willThrow(예외).given(가짜).메서드(...): 이 메서드를 부르면 이 예외를 던져라. (void 메서드는 이 순서로 쓴다)
 * verify(가짜).메서드(...): 이 메서드가 실제로 불렸는지 확인한다. never()면 "한 번도 안 불렸는지".
 *
 * 동시 상황을 "운"에 맡기지 않고, 각 길을 항상 같은 방식으로 확인하는 게 목적이다.
 */
@ExtendWith(MockitoExtension.class)
class SignupServiceTest {

    private static final String HASH = "$2a$10$abcdefghijklmnopqrstuvabcdefghijklmnopqrstuvwxyz012";
    private static final SignupRequest REQUEST = new SignupRequest("testuser01", "Test1234!", "테스트회원");

    @Mock
    private MemberMapper memberMapper;

    @Mock
    private PasswordEncoder passwordEncoder;

    private final TestClock clock = TestClock.at("2026-12-07T10:00:00");

    private SignupService signupService;

    @BeforeEach
    void setUp() {
        signupService = new SignupService(memberMapper, passwordEncoder, clock);
    }

    @Test
    @DisplayName("[FR-AUTH-06] 저장하는 회원에는 비밀번호 원문이 아니라 해시가 들어가고, 가입 시각은 Clock 시각이다")
    void savesHashedPasswordWithClockTime() {
        given(memberMapper.existsByLoginId("testuser01")).willReturn(false);
        given(passwordEncoder.encode("Test1234!")).willReturn(HASH);

        // 진짜 MyBatis는 INSERT 후 DB가 만든 ID를 member 객체에 채운다 (MemberMapper.xml의 useGeneratedKeys).
        // 가짜 매퍼는 아무것도 안 하므로, 같은 일을 직접 흉내 낸다.
        // 안 하면 memberId가 null이라 SignupResponse(long)으로 바꿀 때 NullPointerException이 난다.
        //
        // willAnswer(...): 이 메서드가 불리면 이 코드를 실행해라.
        // invocation.getArgument(0): insert()에 넘어온 첫 번째 값 = 저장하려는 Member
        // ReflectionTestUtils.setField: private 필드에 값을 강제로 넣는 Spring 테스트 도구 (MyBatis가 하는 방식과 같음)
        willAnswer(invocation -> {
            // getArgument(0)은 받는 쪽이 원하는 타입으로 맞춰 주는 메서드라, 바로 setField에 넘기면
            // 자바가 setField(Class, ...) 쪽을 골라 ClassCastException이 난다.
            // 그래서 먼저 Member 변수로 받아 타입을 분명히 한 뒤 넘긴다.
            Member member = invocation.getArgument(0);
            ReflectionTestUtils.setField(member, "memberId", 1L);
            return null;   // insert()는 void라서 돌려줄 값이 없다
        }).given(memberMapper).insert(any(Member.class));

        SignupResponse response = signupService.signup(REQUEST);

        // ArgumentCaptor: 가짜 매퍼에 "실제로 어떤 값이 넘어갔는지" 붙잡아서 꺼내 보는 도구
        ArgumentCaptor<Member> captor = ArgumentCaptor.forClass(Member.class);
        verify(memberMapper).insert(captor.capture());
        Member saved = captor.getValue();

        assertThat(saved.getPasswordHash()).isEqualTo(HASH);
        assertThat(saved.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 7, 10, 0));
        assertThat(response.memberId()).isEqualTo(1L);   // 저장 후 채워진 ID를 응답에 담는지도 확인
    }

    @Test
    @DisplayName("[FR-AUTH-06] 빠른 확인에서 중복이면, 비싼 해시도 저장도 하지 않고 LOGIN_ID_DUPLICATED")
    void duplicateFoundByPreCheck() {
        given(memberMapper.existsByLoginId("testuser01")).willReturn(true);

        assertThatThrownBy(() -> signupService.signup(REQUEST))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getErrorCode())
                        .isEqualTo(ErrorCode.LOGIN_ID_DUPLICATED));

        verify(passwordEncoder, never()).encode(any());   // BCrypt 0.1초를 아꼈는지
        verify(memberMapper, never()).insert(any());
    }

    @Test
    @DisplayName("[FR-AUTH-06] 빠른 확인을 통과했는데 그사이 누가 먼저 가입해 DB가 막으면, 그 예외를 삼키지 않고 그대로 올린다")
    void raceLostAtInsertIsNotSwallowed() {
        // 빠른 확인 때는 "없음"이었지만(given false), 저장하려는 순간 다른 사람이 먼저 넣은 상황을 만든다
        given(memberMapper.existsByLoginId("testuser01")).willReturn(false);
        given(passwordEncoder.encode("Test1234!")).willReturn(HASH);
        willThrow(new DuplicateKeyException("Duplicate entry 'testuser01' for key 'member.uk_member_login_id'"))
                .given(memberMapper).insert(any());

        // 서비스가 이 예외를 잡아서 없애 버리면, 응답은 201인데 회원은 저장 안 된 상태가 된다.
        // 그대로 올라가야 GlobalExceptionHandler가 409 LOGIN_ID_DUPLICATED로 바꾼다 (GlobalExceptionHandlerTest에서 확인).
        assertThatThrownBy(() -> signupService.signup(REQUEST))
                .isInstanceOf(DuplicateKeyException.class);
    }
}