package com.ttak.common.sql;

/**
 * LIKE 검색어 이스케이프 (설계 재검토 A-03, api.md 4.6). 이 프로젝트에서 LIKE 검색어는 반드시 이 메서드를 거친다.
 *
 * [왜 필요한가]
 * LIKE에서 %는 "아무 글자 여러 개", _는 "아무 글자 하나"라는 특별한 뜻이다.
 * 사용자가 "50%"로 검색하면, 이스케이프하지 않으면 "50으로 시작하는 모든 것"이 되어 "500ml 생수"까지 나온다.
 * "%" 하나로 검색하면 전체 상품이 나온다 (검색 조건이 무의미해지고, 매번 전체를 읽는 무거운 조회가 됨).
 *
 * [어떻게]
 * 특별한 글자 앞에 \를 붙여 "글자 그대로"라고 알린다. SQL에는 ESCAPE '\\'를 같이 쓴다 (ProductMapper.xml).
 *   \ → \\   (이스케이프 문자 자신을 먼저 바꿔야 한다. 나중에 바꾸면 앞에서 붙인 \까지 두 번 바뀐다)
 *   % → \%
 *   _ → \_
 *
 * 값은 #{}(PreparedStatement)로 넘긴다. 이스케이프는 SQL 인젝션 방어가 아니라 "검색 뜻"을 지키는 일이다.
 */
public final class LikeEscaper {

    private LikeEscaper() {
    }

    public static String escape(String keyword) {
        if (keyword == null) {
            return null;
        }
        return keyword
                .replace("\\", "\\\\")   // 순서 중요: 역슬래시 먼저
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}