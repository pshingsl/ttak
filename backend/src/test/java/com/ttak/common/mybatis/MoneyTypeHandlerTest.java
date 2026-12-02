package com.ttak.common.mybatis;

import com.ttak.common.money.Money;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MoneyTypeHandlerTest {

    private final MoneyTypeHandler handler = new MoneyTypeHandler();

    @Mock
    private PreparedStatement ps;

    @Mock
    private ResultSet rs;

    @Test
    @DisplayName("[3장] Money는 BIGINT로 저장한다")
    void writesValueAsLong() throws SQLException {
        handler.setParameter(ps, 1, Money.of(15_000), null);

        verify(ps).setLong(1, 15_000L);
    }

    @Test
    @DisplayName("[3장] BIGINT 값을 Money로 읽는다")
    void readsLongAsMoney() throws SQLException {
        given(rs.getLong("amount")).willReturn(15_000L);
        given(rs.wasNull()).willReturn(false);

        assertThat(handler.getResult(rs, "amount")).isEqualTo(Money.of(15_000));
    }

    @Test
    @DisplayName("[3장] DB의 NULL은 0원이 아니라 null로 읽는다")
    void nullColumnIsNullNotZero() throws SQLException {
        given(rs.getLong("amount")).willReturn(0L);   // JDBC는 NULL을 0으로 돌려준다
        given(rs.wasNull()).willReturn(true);

        assertThat(handler.getResult(rs, "amount")).isNull();
    }

    @Test
    @DisplayName("[3장] 진짜 0원은 Money.ZERO로 읽는다")
    void zeroColumnIsZero() throws SQLException {
        given(rs.getLong("amount")).willReturn(0L);
        given(rs.wasNull()).willReturn(false);

        assertThat(handler.getResult(rs, "amount")).isEqualTo(Money.ZERO);
    }
}