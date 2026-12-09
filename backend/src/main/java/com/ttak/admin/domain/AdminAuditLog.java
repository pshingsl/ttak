package com.ttak.admin.domain;

import lombok.Getter;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;

/**
 * 관리자 작업 기록 한 줄 (ERD admin_audit_log, POL-36). 추가만 하고 고치지 않는다.
 *
 * [담는 값을 생성 메서드가 정한다] (7-1 약점 3)
 * before/after에 무엇이든 넣을 수 있는 생성 메서드를 두지 않는다.
 * "판매자 객체를 통째로 넣기"가 가능하면, 언젠가 계좌번호가 기록에 들어간다.
 * 그래서 작업 종류에 맞는 생성 메서드만 두고, 그 안에서 담을 키를 정한다. 지금은 상태 변경(statusChanged) 하나.
 *
 * [Map<String, String>인 이유]
 * SQL에서 JSON_OBJECT(키, 값, ...)로 JSON을 만든다 (AdminAuditLogMapper.xml).
 * 따옴표·역슬래시 처리를 MySQL이 해서, 문자열을 직접 이어 붙여 JSON을 만들다 깨지는 일이 없다.
 */
@Getter
public class AdminAuditLog {

    private static final int REASON_MAX = 500;   // DB VARCHAR(500)
    private static final String STATUS_KEY = "status";
    private static final String RATE_KEY = "rateBps";

    private Long adminAuditLogId;
    private Long adminId;
    private AdminActionType actionType;
    private AuditTargetType targetType;
    private Long targetId;
    private Map<String, String> beforeValue;
    private Map<String, String> afterValue;
    private String reason;
    private LocalDateTime createdAt;

    /** MyBatis 전용 */
    private AdminAuditLog() {
    }

    /**
     * 상태 변경 기록. before = {"status": fromStatus}, after = {"status": toStatus}.
     *
     * @param reason 반려 사유처럼 관리자가 입력한 이유. 없으면 null
     */
    public static AdminAuditLog statusChanged(long adminId, AdminActionType actionType, AuditTargetType targetType,
                                              long targetId, String fromStatus, String toStatus,
                                              String reason, LocalDateTime now) {
        AdminAuditLog log = new AdminAuditLog();
        log.adminId = adminId;
        log.actionType = Objects.requireNonNull(actionType, "actionType");
        log.targetType = Objects.requireNonNull(targetType, "targetType");
        log.targetId = targetId;
        // Map.of: 바꿀 수 없는 Map. 만든 뒤 누가 키를 더 넣을 수 없다
        log.beforeValue = Map.of(STATUS_KEY, Objects.requireNonNull(fromStatus, "fromStatus"));
        log.afterValue = Map.of(STATUS_KEY, Objects.requireNonNull(toStatus, "toStatus"));
        if (reason != null && reason.length() > REASON_MAX) {
            throw new IllegalArgumentException("reason은 " + REASON_MAX + "자를 넘을 수 없습니다");
        }
        log.reason = reason;
        log.createdAt = Objects.requireNonNull(now, "now");
        return log;
    }

    /**
     * 수수료율 등록 기록 (FR-ADM-01, POL-36).
     * before = {"rateBps": 직전 요율} (직전 요율이 없는 첫 요율이면 null)
     * after  = {"categoryId": ..., "rateBps": ..., "validFrom": ...}
     * 담는 키를 여기서 정한다 (클래스 주석: 무엇이든 넣을 수 있는 생성 메서드를 두지 않는다)
     */
    public static AdminAuditLog feeRateRegistered(long adminId, long feeRateId, long categoryId,
                                                  Integer previousRateBps, int newRateBps,
                                                  LocalDateTime validFrom, LocalDateTime now) {
        AdminAuditLog log = new AdminAuditLog();
        log.adminId = adminId;
        log.actionType = AdminActionType.FEE_RATE_CHANGE;
        log.targetType = AuditTargetType.FEE_RATE;
        log.targetId = feeRateId;
        log.beforeValue = previousRateBps == null ? null : Map.of(RATE_KEY, String.valueOf(previousRateBps));
        log.afterValue = Map.of(
                "categoryId", String.valueOf(categoryId),
                RATE_KEY, String.valueOf(newRateBps),
                "validFrom", Objects.requireNonNull(validFrom, "validFrom").toString());
        log.createdAt = Objects.requireNonNull(now, "now");
        return log;
    }
}