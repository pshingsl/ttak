package com.ttak.mockbank.transfer.mapper;

import com.ttak.mockbank.transfer.domain.Transfer;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

/** transfer 테이블 SQL. SQL은 resources/mapper/transfer/TransferMapper.xml */
@Mapper
public interface TransferMapper {

    /** 같은 멱등 키가 이미 있으면 uk_transfer_idempotency_key 위반 */
    void insert(Transfer transfer);

    Optional<Transfer> findByIdempotencyKey(@Param("idempotencyKey") String idempotencyKey);
}