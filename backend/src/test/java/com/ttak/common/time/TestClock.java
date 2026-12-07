package com.ttak.common.time;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 테스트에서 "지금"을 마음대로 정하고 움직이는 시계.
 *
 * 사용 예:
 *   TestClock clock = TestClock.at("2026-12-07T10:00:00");   // 서울 시각 10시로 멈춤
 *   clock.advance(Duration.ofMinutes(30));                   // 30분 뒤로 이동
 *
 * 진짜 시계(Clock.system)를 쓰면 "30분 뒤 만료"를 확인하려고 테스트가 30분을 기다려야 한다.
 * 이 시계를 서비스에 넣으면 기다리지 않고 바로 확인할 수 있다.
 *
 * 여러 스레드가 동시에 쓰는 상황은 고려하지 않았다. 테스트 하나 안에서만 쓴다.
 */
public class TestClock extends Clock {

    private Instant instant;
    private final ZoneId zone;

    private TestClock(Instant instant, ZoneId zone) {
        this.instant = instant;
        this.zone = zone;
    }

    /** 서울 시각 기준으로 멈춘 시계를 만든다. 형식: "2026-12-07T10:00:00" */
    public static TestClock at(String seoulDateTime) {
        Instant instant = LocalDateTime.parse(seoulDateTime).atZone(ClockConfig.SEOUL).toInstant();
        return new TestClock(instant, ClockConfig.SEOUL);
    }

    /** 시계를 앞으로 옮긴다. */
    public void advance(Duration duration) {
        instant = instant.plus(duration);
    }

    // 아래 세 메서드는 java.time.Clock을 상속하면 반드시 구현해야 하는 것들이다.

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new TestClock(instant, zone);
    }

    @Override
    public Instant instant() {
        return instant;
    }

    /** 시계를 다른 시각으로 다시 맞춘다. 여러 테스트가 같은 TestClock 빈을 쓸 때, 테스트마다 시작 시각을 맞추는 용도. */
    public void reset(String seoulDateTime) {
        instant = LocalDateTime.parse(seoulDateTime).atZone(ClockConfig.SEOUL).toInstant();
    }
}