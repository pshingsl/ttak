package com.ttak.common.config;

/**
 * 정산 주기 (POL-14)
 * 운영은 WEEKLY 고정, DAILY는 개발할 때 정산 흐름을 매일 확인하기 위한 값이다.
 */
public enum SettlementCycle {
    DAILY, // 일일
    WEEKLY // 주간
}
