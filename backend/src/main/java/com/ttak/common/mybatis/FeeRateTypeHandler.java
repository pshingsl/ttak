package com.ttak.common.mybatis;

import com.ttak.common.money.FeeRate;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedTypes;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * FeeRate <-> INT(bps) 변환 (POL-03).
 * DB에 범위 밖 값(0, 10001 등)이 있으면 FeeRate 생성자에서 예외가 나서 읽기가 실패한다.
 */
@MappedTypes(FeeRate.class)
public class FeeRateTypeHandler extends BaseTypeHandler<FeeRate> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, FeeRate parameter, JdbcType jdbcType)
            throws SQLException {
        ps.setInt(i, parameter.basisPoints());
    }

    @Override
    public FeeRate getNullableResult(ResultSet rs, String columnName) throws SQLException {
        int bps = rs.getInt(columnName);
        return rs.wasNull() ? null : FeeRate.ofBasisPoints(bps);
    }

    @Override
    public FeeRate getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        int bps = rs.getInt(columnIndex);
        return rs.wasNull() ? null : FeeRate.ofBasisPoints(bps);
    }

    @Override
    public FeeRate getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        int bps = cs.getInt(columnIndex);
        return cs.wasNull() ? null : FeeRate.ofBasisPoints(bps);
    }
}