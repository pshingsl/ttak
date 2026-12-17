package com.ttak.demo.dto;

/** 데모 회원의 현재 상태 (DemoDataMapper.findMember). 비밀번호 해시는 BCrypt 비교에만 쓰고 로그에 남기지 않는다 */
public record DemoMemberRow(long memberId, String passwordHash, String nickname, String status) {

    @Override
    public String toString() {
        return "DemoMemberRow[memberId=" + memberId + ", status=" + status + "]";
    }
}