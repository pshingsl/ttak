package com.ttak.product.storage;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

/**
 * 서버 디스크에 이미지를 저장한다 (8-2 결정 (가)).
 * 배포 서버에서는 storage-dir에 Docker 볼륨을 연결해, 컨테이너를 새로 만들어도 파일이 남게 한다 (#13).
 *
 * [경로 조작 방어] (S-03 4번)
 * key는 서버가 만든 값이지만, 혹시 "../../etc/passwd" 같은 값이 들어와도 저장 폴더 밖으로 나가지 못하게
 * 마지막에 한 번 더 확인한다. normalize(): "a/../b" 같은 경로를 "b"로 정리한다.
 * 정리한 경로가 저장 폴더로 시작하지 않으면 거부한다.
 */
@Component
public class LocalImageStorage implements ImageStorage {

    private final Path root;

    public LocalImageStorage(ImageProperties properties) {
        // toAbsolutePath: "./data/images" 같은 상대 경로를 서버가 실행된 폴더 기준의 전체 경로로 바꾼다
        this.root = Path.of(properties.storageDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);   // 폴더가 없으면 만든다. 이미 있으면 아무것도 안 함
        } catch (IOException e) {
            throw new UncheckedIOException("이미지 저장 폴더를 만들 수 없습니다: " + root, e);
        }
    }

    @Override
    public void save(String key, byte[] content) {
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            // CREATE_NEW: 같은 이름의 파일이 있으면 실패한다. UUID라 겹칠 일은 없지만, 덮어쓰기는 절대 하지 않는다
            Files.write(target, content, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new UncheckedIOException("이미지 저장 실패: " + key, e);
        }
    }

    @Override
    public Optional<Resource> load(String key) {
        Path target = resolve(key);
        return Files.isRegularFile(target) ? Optional.of(new FileSystemResource(target)) : Optional.empty();
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            // 치우기 실패는 요청을 실패시킬 이유가 아니다. 남은 파일은 P3 정리 배치가 지운다
            throw new UncheckedIOException("이미지 삭제 실패: " + key, e);
        }
    }

    /** key를 실제 파일 경로로. 저장 폴더 밖이면 거부 */
    private Path resolve(String key) {
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("저장 폴더 밖의 경로입니다");
        }
        return target;
    }
}