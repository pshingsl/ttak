package com.ttak.common.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * 비밀번호를 암호화(해시)하는 도구를 빈으로 등록한다 (NFR-SEC-04).
 *
 * [해시란]
 * 비밀번호를 "되돌릴 수 없는" 문자열로 바꾸는 것이다. 암호화(되돌릴 수 있음)와 다르다.
 *   "Test1234!" → "$2a$10$N9qo8uLOickgx2ZMRZoMye...(60자)"
 * 로그인할 때는 입력한 비밀번호를 같은 방식으로 다시 해시해서 비교한다. 원래 비밀번호를 꺼낼 필요가 없다.
 * 그래서 DB가 통째로 유출되어도 비밀번호 원문은 나가지 않는다.
 *
 * [왜 BCrypt인가]
 * 1. 일부러 느리다: 해시 하나에 약 0.1초. 사람이 로그인할 때는 티가 안 나지만,
 *    유출된 해시를 맞히려고 1초에 수십억 번 대입하는 공격은 수백만 배 느려진다. (SHA-256은 너무 빨라서 비밀번호에 부적합)
 * 2. 소금(salt)을 자동으로 넣는다: 같은 비밀번호라도 해시할 때마다 결과가 다르다.
 *    그래서 "이 해시 = 1234" 같은 미리 계산한 표로 한 번에 맞힐 수 없다. 소금은 해시 문자열 안에 함께 저장된다.
 *
 * [해시 문자열 읽는 법]  $2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy
 *   $2a      BCrypt 방식
 *   $10      느리게 만드는 정도(2의 10제곱 = 1,024번 반복). 기본값
 *   다음 22자 소금
 *   나머지 31자 실제 해시
 *
 * [72바이트 제한]
 * BCrypt는 비밀번호의 앞 72바이트만 쓴다. 그래서 가입 규칙에서 비밀번호를 64자 이하로 막는다 (api.md 4.1-1).
 *
 * 다른 선택지: PasswordEncoderFactories.createDelegatingPasswordEncoder()는 해시 앞에 "{bcrypt}"를 붙여서
 * 나중에 다른 방식으로 바꾸기 쉽게 해 준다. 지금은 방식을 바꿀 계획이 없고 요구사항이 BCrypt라서 단순한 쪽을 썼다.
 *
 * 느린 정도(10)를 바꾸면, 기존 회원 해시는 예전 값 그대로라 AuthService의 가짜 해시와 비교 시간이 달라진다
 * (없는 아이디가 드러남). 바꿀 때는 그 문제를 함께 처리한다.
 */
@Configuration
public class PasswordConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
