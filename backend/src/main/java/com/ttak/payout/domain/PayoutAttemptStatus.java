package com.ttak.payout.domain;

/** 지급 시도 상태 (state-machines.md 7장). ■ = 최종 상태 */
public enum PayoutAttemptStatus {
    REQUESTED,   // 저장 후 은행 호출 전·중 (T-60). 앱이 이 상태로 멈추면 다음 실행에서 결과를 조회
    SUCCEEDED,   // 은행 성공 ■
    FAILED,      // 명확한 실패 ■ (시도 횟수에 셈)
    UNKNOWN,     // 응답 없음 (T-62). 새로 보내지 않고 결과를 조회
    DEFERRED;    // 은행 점검 중 ■ (횟수에 세지 않음, 다음 실행에 새 시도. #12 결정으로 P1에 포함)

    /** 은행이 실제로 받았는지 우리가 모르는 상태. 이런 시도가 있으면 새로 보내지 않는다 (POL-20) */
    public boolean isOutcomeUnknown() {
        return this == REQUESTED || this == UNKNOWN;
    }
}