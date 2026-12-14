package com.ttak;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;


/**
 * 앱 전체를 띄우는 통합 테스트에 붙이는 어노테이션.
 * 아래 세 어노테이션을 한 번에 붙인 것과 같다 (Java의 "메타 어노테이션").
 *
 *   @SpringBootTest                            앱 전체를 띄움
 *   @ActiveProfiles("test")                    application-test.yml의 가짜 비밀값을 씀
 *   @Import(TestcontainersConfiguration.class) Docker로 진짜 MySQL을 띄움
 *
 * 왜 묶었나:
 * @ActiveProfiles("test")를 빠뜨리면 내 PC에서는 .env의 진짜 비밀값을 읽어 통과하고,
 * .env가 없는 GitHub Actions에서만 실패한다. 하나로 묶으면 빠뜨릴 수 없다.
 * @Import(TestClockConfiguration.class)      진짜 시계 대신 움직일 수 있는 TestClock을 씀
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestClockConfiguration.class, TestPgConfiguration.class,
        TestBankConfiguration.class}) // 진짜 Toss·모의 은행 대신 FakePgClient·FakeBankClient를 씀
public @interface IntegrationTest {
}
