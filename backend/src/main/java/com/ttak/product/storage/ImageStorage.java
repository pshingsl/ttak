package com.ttak.product.storage;

import org.springframework.core.io.Resource;

import java.util.Optional;

/**
 * 이미지 파일을 저장하고 꺼내는 곳.
 *
 * [인터페이스로 나눈 이유] (8-2 결정)
 * 지금은 서버 디스크(LocalImageStorage)에 둔다. 나중에 오브젝트 스토리지(S3 호환)로 옮기더라도
 * 업로드 검증·DB 저장 코드는 그대로 두고, 이 인터페이스의 구현체만 바꾸면 된다.
 *
 * key는 항상 서버가 만든 값(products/연/월/UUID.확장자)이다. 사용자 입력을 key로 넘기지 않는다.
 */
public interface ImageStorage {

    /**
     * 저장한다. 같은 key가 이미 있으면 덮어쓰지 않고 실패한다
     */
    void save(String key, byte[] content);

    /**
     * 꺼낸다. 없으면 빈 값
     */
    Optional<Resource> load(String key);

    /**
     * 지운다. 없어도 실패하지 않는다. DB 저장이 실패했을 때 방금 올린 파일을 치우는 데 쓴다
     */
    void delete(String key);
}