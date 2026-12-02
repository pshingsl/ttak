package com.ttak.common.mybatis;

import com.ttak.common.money.FeeRate;
import org.apache.ibatis.executor.result.ResultMapException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class FeeRateTypeHandlerTest {

    private final FeeRateTypeHandler handler = new FeeRateTypeHandler();

    @Mock
    private PreparedStatement ps;

    @Mock
    private ResultSet rs;

    @Test
    @DisplayName("[POL-03] FeeRate는 bps INT로 저장한다")
    void writesBasisPoints() throws SQLException {
        handler.setParameter(ps, 1, FeeRate.ofBasisPoints(1_080), null);

        verify(ps).setInt(1, 1_080);
    }

    @Test
    @DisplayName("[POL-03] bps INT 값을 FeeRate로 읽는다")
    void readsBasisPoints() throws SQLException {
        given(rs.getInt("fee_rate_bps")).willReturn(1_080);
        given(rs.wasNull()).willReturn(false);

        assertThat(handler.getResult(rs, "fee_rate_bps")).isEqualTo(FeeRate.ofBasisPoints(1_080));
    }

    @Test
    @DisplayName("[POL-03] DB의 NULL은 null로 읽는다")
    void nullColumnIsNull() throws SQLException {
        given(rs.getInt("fee_rate_bps")).willReturn(0);
        given(rs.wasNull()).willReturn(true);

        assertThat(handler.getResult(rs, "fee_rate_bps")).isNull();
    }

    @Test
    @DisplayName("[POL-03] DB에 0bps가 있으면 수수료 0원으로 계산하지 않고 읽기가 실패한다")
    void invalidRateInDbFails() throws SQLException {
        given(rs.getInt("fee_rate_bps")).willReturn(0);
        given(rs.wasNull()).willReturn(false);

        assertThatThrownBy(() -> handler.getResult(rs, "fee_rate_bps"))
                .isInstanceOf(ResultMapException.class)
                .hasCauseInstanceOf(IllegalArgumentException.class);
    }
}