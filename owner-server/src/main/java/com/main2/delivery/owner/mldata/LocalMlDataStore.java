package com.main2.delivery.owner.mldata;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

// 개발용 저장소: 내 PC 폴더 (기본 ~/ddip-ml-data). ml-python 도 같은 폴더를 읽고 씀
@Component
@ConditionalOnProperty(name = "ddip.ml-data.store", havingValue = "local", matchIfMissing = true)
public class LocalMlDataStore implements MlDataStore {

    private final Path root;

    public LocalMlDataStore(@Value("${ddip.ml-data.local-dir:${user.home}/ddip-ml-data}") String localDir) {
        String dir = localDir == null || localDir.isBlank()   // .env 에 ML_DATA_DIR= 로 비워 둔 경우
                ? System.getProperty("user.home") + "/ddip-ml-data"
                : localDir;
        this.root = Path.of(dir).toAbsolutePath().normalize();
    }

    @Override
    public void write(String key, String text) {
        Path path = resolve(key);
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, text, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new MlDataException("ML 데이터 쓰기 실패: " + key, e);
        }
    }

    @Override
    public String read(String key) {
        Path path = resolve(key);
        if (!Files.isRegularFile(path)) {
            throw new MlDataNotFoundException(key);
        }
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new MlDataException("ML 데이터 읽기 실패: " + key, e);
        }
    }

    // "../" 같은 키로 폴더 밖을 못 건드리게
    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new MlDataException("잘못된 키: " + key);
        }
        return path;
    }
}
