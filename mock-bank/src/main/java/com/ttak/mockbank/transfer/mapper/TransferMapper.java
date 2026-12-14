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

    /**
     * 가장 최근에 커밋된 값을 읽는다 (잠금 읽기, FOR SHARE). 같은 키의 동시 요청에서 저장 경쟁에 진 쪽이 쓴다.
     * 보통 읽기는 트랜잭션 처음 읽은 시점의 값만 보여서(REPEATABLE READ), 방금 커밋된 다른 요청의 기록이 안 보인다 (#12 12-6)
     */
    Optional<Transfer> findLatestByIdempotencyKey(@Param("idempotencyKey") String idempotencyKey);
}