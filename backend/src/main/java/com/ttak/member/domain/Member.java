package com.ttak.member.domain;

import lombok.Getter;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * 회원 (ERD member).
 *
 * [도메인 객체 규칙] (conventions.md 1장, 5장)
 * - Spring도 MyBatis도 모른다. import에 org.springframework, org.apache.ibatis가 없다.
 * - 값은 정해진 생성 메서드로만 만든다. 아무 값이나 넣을 수 있는 public 생성자나 setter를 두지 않는다.
 *
 * [생성 메서드에서 검사하는 이유]
 * DB에도 CHECK 제약(ck_member_login_method, ck_member_password)이 있지만,
 * DB까지 가서 막히면 오류 메시지가 DB 문장이라 원인을 찾기 어렵다.
 * 만드는 순간 막으면 "어느 코드가 잘못 만들었는지"가 스택 트레이스에 바로 나온다.
 * DB 제약은 이 검사를 거치지 않는 경로(직접 SQL 등)를 막는 마지막 방어선이다.
 *
 * [@ToString을 붙이지 않은 이유]
 * Lombok의 @ToString이나 @Data를 붙이면 toString()에 passwordHash가 들어간다.
 * 누군가 log.info("회원: {}", member)를 쓰는 순간 비밀번호 해시가 로그에 남는다 (conventions.md 10장).
 * 그래서 @Getter만 쓴다 (Lombok 규칙도 @Getter, @RequiredArgsConstructor만 허용).
 *
 * [이 객체를 API 응답으로 그대로 돌려주지 않는다] (conventions.md 9장)
 * getPasswordHash()가 public이라, 컨트롤러가 이 객체를 그대로 돌려주면 Jackson이 비밀번호 해시를 JSON에 넣는다.
 * 응답은 항상 필요한 값만 담은 DTO로 바꿔서 돌려준다.
 */
@Getter
public class Member {

    private Long memberId;
    private String kakaoId;
    private String loginId;
    private String passwordHash;
    private String nickname;
    private String email;
    private MemberStatus status;
    private LocalDateTime lastLoginAt;
    private LocalDateTime withdrawnAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;


    /**
     * MyBatis 전용 생성자. DB에서 읽은 값을 채울 때 MyBatis가 이 생성자로 빈 객체를 만든 뒤,
     * 필드에 값을 직접 넣는다 (setter가 없으면 MyBatis는 필드에 직접 넣는다).
     * private이라서 우리 코드에서는 쓸 수 없다. 우리 코드는 아래 생성 메서드만 쓴다.
     */
    private Member() {
    }

    /** DB 컬럼 길이 (ERD member). 이보다 길면 DB가 거부하므로, 만들 때 먼저 막는다. */
    private static final int LOGIN_ID_MAX = 30;
    private static final int NICKNAME_MAX = 50;

    /**
     * 아이디·비밀번호로 가입하는 회원을 만든다 (FR-AUTH-06).
     *
     * 비밀번호는 서비스에서 PasswordEncoder로 해시한 값을 받는다.
     * 해시를 도메인 안에서 하지 않는 이유: PasswordEncoder는 Spring 도구라서, 여기서 쓰면 도메인이 Spring을 알게 된다.
     * 그래서 파라미터 이름을 password가 아니라 passwordHash로 지어, 원문을 넣으면 안 된다는 걸 이름으로 보여준다.
     *
     * @param now 가입 시각. 서비스가 LocalDateTime.now(clock)으로 구해서 넘긴다 (conventions.md 4장)
     */
    public static Member signUpWithLoginId(String loginId, String passwordHash, String nickname, LocalDateTime now) {
        Member member = new Member();
        member.loginId = requireText(loginId, "loginId", LOGIN_ID_MAX);
        member.passwordHash = requireText(passwordHash, "passwordHash", 100);   // ck_member_password와 같은 규칙
        member.nickname = requireText(nickname, "nickname", NICKNAME_MAX);
        member.status = MemberStatus.ACTIVE;
        member.createdAt = Objects.requireNonNull(now, "now");
        member.updatedAt = now;
        // kakaoId, email은 null로 둔다. loginId가 있으니 ck_member_login_method를 만족한다.
        return member;
    }

    /**
     * 비어 있으면 예외. 사용자가 보낸 값의 검사는 요청 DTO에서 먼저 하므로(6-3b),
     * 여기까지 빈 값이 왔다면 우리 코드의 실수다. 그래서 BusinessException이 아니라 IllegalArgumentException을 쓴다.
     * (BusinessException은 "사용자가 규칙을 어겼다"는 뜻이라 400·409 응답이 되고,
     *  IllegalArgumentException은 "프로그램이 잘못됐다"는 뜻이라 500이 되고 ERROR 로그가 남는다)
     *
     * 예외 메시지에는 필드 이름만 넣고 값은 넣지 않는다. passwordHash가 로그에 남지 않게.
     */
    private static String requireText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + "는 비어 있을 수 없습니다");
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + "는 " + maxLength + "자를 넘을 수 없습니다");
        }
        return value;
    }

    /** 정상 회원인지. 탈퇴한 회원은 로그인·재발급할 수 없다 (API 4.1, 4.2). */
    public boolean isActive() {
        return status == MemberStatus.ACTIVE;
    }
}
