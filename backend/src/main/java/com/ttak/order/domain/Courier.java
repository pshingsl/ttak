package com.ttak.order.domain;

/**
 * 택배사 코드 (FR-DLV-01, 10-2 결정: 정해진 목록만 받음).
 * 자유 입력이면 같은 택배사가 "CJ", "cj", "CJ대한통운"처럼 여러 이름으로 저장된다. 목록으로 받으면 표기가 하나로 고정되고,
 * 나중에 택배 조회 연동(범위 밖, policies.md)을 붙일 때도 코드로 바로 찾을 수 있다.
 * DB에는 이름(CJ 등)이 문자열로 저장된다 (MyBatis 기본 Enum 변환).
 *
 * 화면에 보여줄 한국어 이름은 프론트가 코드로 바꿔 보여준다.
 */
public enum Courier {
    CJ,       // CJ대한통운
    HANJIN,   // 한진택배
    LOTTE,    // 롯데택배
    EPOST,    // 우체국택배
    LOGEN;    // 로젠택배

    /**
     * 요청 DTO의 @Pattern이 쓰는 정규식. 애노테이션에는 상수만 넣을 수 있어서 Enum에서 만들어 쓰지 못한다.
     * 택배사를 추가하면 여기도 같이 바꿔야 한다 → CourierTest가 둘이 같은지 확인한다 (빠뜨리면 테스트 실패)
     */
    public static final String CODE_REGEX = "CJ|HANJIN|LOTTE|EPOST|LOGEN";
}