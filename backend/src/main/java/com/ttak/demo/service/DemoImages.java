package com.ttak.demo.service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * 데모 기본 상품의 대표 이미지를 코드로 그린다 (#13 결정).
 *
 * [파일을 저장소에 넣지 않고 그리는 이유]
 * 바이너리 이미지를 Git에 넣으면 저장소가 무거워지고, 서버에 손으로 복사하는 단계가 생긴다.
 * 색 배경 + 원 하나라 글꼴이 필요 없다 (컨테이너에 한글 글꼴이 없어도 됨). 같은 색이면 항상 같은 파일이 나온다.
 * Spring Boot는 기본으로 헤드리스(화면 없음) 모드라 서버에서도 그릴 수 있다.
 */
final class DemoImages {

    private static final int SIZE = 600;

    private DemoImages() {
    }

    /** rgb 색 배경에 반투명 흰 원을 그린 600×600 PNG */
    static byte[] png(int rgb) {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(rgb));
            g.fillRect(0, 0, SIZE, SIZE);
            g.setColor(new Color(255, 255, 255, 90));
            g.fillOval(SIZE / 4, SIZE / 4, SIZE / 2, SIZE / 2);
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(image, "png", out)) {
                throw new IllegalStateException("PNG를 쓸 수 있는 ImageIO 모듈이 없습니다");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("데모 이미지 만들기 실패", e);
        }
        return out.toByteArray();
    }
}