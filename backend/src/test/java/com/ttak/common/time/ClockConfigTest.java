package com.ttak.common.time;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.ZoneId;
import static org.assertj.core.api.Assertions.assertThat;

public class ClockConfigTest {

    // * 주의: withZone()은 새 시계를 만든다. 그 시계는 원래 시계를 advance()해도 따라 움직이지 않는다.
    @Test
    @DisplayName("[POL-13] 서비스 시계는 서버 시간대와 상관없이 Asia/Seoul이다")
    void clockUseSeoul() {
        assertThat(new ClockConfig().clock().getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
    }

    @Test
    @DisplayName("[POL-13] 서비스 시계는 초 단위로 끊어서 준다 (DB DATETIME 반올림 방지)")
    void clockHasNoFractionOfSecond() {
        Clock clock = new ClockConfig().clock();

        assertThat(clock.instant().getNano()).isZero();
    }
}
