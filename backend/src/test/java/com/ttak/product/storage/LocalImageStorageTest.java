package com.ttak.product.storage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocalImageStorageTest {

    /** @TempDir: JUnit이 테스트마다 빈 임시 폴더를 만들고, 끝나면 지워 준다 */
    @TempDir
    Path tempDir;

    private LocalImageStorage storage() {
        return new LocalImageStorage(new ImageProperties(tempDir.toString(), DataSize.ofMegabytes(5), "/images/"));
    }

    @Test
    @DisplayName("[8-2] 저장한 파일을 다시 꺼낼 수 있고, 지우면 없어진다")
    void saveLoadDelete() throws Exception {
        LocalImageStorage storage = storage();

        storage.save("products/2026/12/a.png", new byte[]{1, 2, 3});

        assertThat(storage.load("products/2026/12/a.png")).isPresent()
                .get().satisfies(r -> assertThat(r.getContentAsByteArray()).containsExactly(1, 2, 3));
        storage.delete("products/2026/12/a.png");
        assertThat(storage.load("products/2026/12/a.png")).isEmpty();
    }

    @Test
    @DisplayName("[S-03 4번] 저장 폴더 밖으로 나가는 경로(../)는 거부한다")
    void pathTraversalIsRejected() {
        LocalImageStorage storage = storage();

        assertThatThrownBy(() -> storage.save("../escape.png", new byte[]{1}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(Files.exists(tempDir.getParent().resolve("escape.png"))).isFalse();
    }

    @Test
    @DisplayName("[8-2] 같은 이름의 파일을 덮어쓰지 않는다")
    void neverOverwrites() {
        LocalImageStorage storage = storage();
        storage.save("products/2026/12/a.png", new byte[]{1});

        assertThatThrownBy(() -> storage.save("products/2026/12/a.png", new byte[]{2}))
                .isInstanceOf(RuntimeException.class);
    }
}