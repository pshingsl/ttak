package com.ttak.demo.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 데모 데이터 만들기 설정 (FR-AUTH-07, application.yml ttak.demo.seed).
 * 데모 계정 아이디 목록·상품 상한·보호 상품 ID는 DemoProperties(ttak.demo)에 있다. 여기는 "무엇으로 만들지"만.
 *
 * @param onStartup     앱이 켜질 때 데모 데이터가 없으면 만든다 (로컬·서버 true, 자동 테스트 false)
 * @param sellerLoginId 데모 계정 중 판매자인 아이디 (나머지는 구매자). ttak.demo.login-ids 안에 있어야 한다
 * @param password      데모 계정 비밀번호. **README에 공개하는 값이라 비밀이 아니다** (FR-AUTH-07) → 환경변수가 아니라 설정 파일
 */
@ConfigurationProperties(prefix = "ttak.demo.seed")
public record DemoSeedProperties(boolean onStartup, String sellerLoginId, String password) {
}