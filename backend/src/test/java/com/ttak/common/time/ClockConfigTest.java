package com.ttak.common.time;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

public class ClockConfigTest {

    @Test
    @DisplayName("[POL-13] 서비스 시계는 서버 시간대와 상관없이 Asia/Seoul이다")
    void clockUseSeoul() {
        assertThat(new ClockConfig().clock().getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
    }
}
