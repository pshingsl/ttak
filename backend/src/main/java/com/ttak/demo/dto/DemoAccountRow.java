package com.ttak.demo.dto;

/** 데모 판매자의 현재 정산 계좌 (가린 값만, 암호문은 읽지 않음) */
public record DemoAccountRow(String bankCode, String accountNumberMasked, String accountHolder) {

    @Override
    public String toString() {
        return "DemoAccountRow[bankCode=" + bankCode + ", 계좌·예금주 가림]";
    }
}