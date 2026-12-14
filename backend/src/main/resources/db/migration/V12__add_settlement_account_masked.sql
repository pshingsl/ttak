-- =====================================================================
-- V12: 정산에 가린 계좌번호 칸 추가 (POL-37, #12 12-5 결정)
--
-- 관리자 지급 상세에 "어느 계좌로 보냈는지"를 보여주려면 가린 계좌번호가 필요하다.
-- POL-37은 계좌번호 복호화를 "지급 요청을 보낼 때만" 허용하므로, 화면을 위해 복호화하지 않고
-- 2차 확정(T-41) 때 판매자 계좌의 가린 값(seller_account.account_number_masked)을 암호문과 함께 복사해 둔다.
--
-- [NULL 허용인 이유] 이 파일 전에 2차 확정된 정산에는 가린 값이 없다.
-- 지금의 판매자 계좌에서 채우면 그 뒤에 계좌를 바꾼 판매자는 "보낸 계좌"와 다른 값이 들어가므로 채우지 않는다.
-- 새 정산은 Settlement.secondConfirm이 반드시 넣는다 (requireNonNull)
-- =====================================================================

ALTER TABLE settlement
    ADD COLUMN account_number_masked VARCHAR(30) NULL
        COMMENT '가린 계좌번호 (2차 확정 때 seller_account에서 복사, 화면용, POL-37)' AFTER account_number_enc,
    -- 가린 값은 암호문이 있을 때만 (PENDING 정산에 가린 값만 들어가는 실수를 막음)
    ADD CONSTRAINT ck_settlement_masked CHECK (account_number_masked IS NULL OR account_number_enc IS NOT NULL);