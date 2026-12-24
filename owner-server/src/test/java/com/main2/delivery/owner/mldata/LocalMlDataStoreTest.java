package com.main2.delivery.owner.mldata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

// 개발용 저장소 (DUDU-130): ml-python LocalStore 와 같은 규칙 (폴더 밖 금지, 없으면 NotFound)
class LocalMlDataStoreTest {

    @TempDir
    Path dir;

    @Test
    void 쓰고_읽기_폴더는_자동으로_만듦() {
        LocalMlDataStore store = new LocalMlDataStore(dir.toString());

        store.write("churn/20261223-070000/train.csv", "user_id,orders\n1,2\n");

        assertThat(store.read("churn/20261223-070000/train.csv")).isEqualTo("user_id,orders\n1,2\n");
    }

    @Test
    void 없는_파일은_NotFound() {
        LocalMlDataStore store = new LocalMlDataStore(dir.toString());

        assertThatThrownBy(() -> store.read("churn/none/predictions.csv")).isInstanceOf(MlDataNotFoundException.class);
    }

    @Test
    void 폴더_밖_경로는_막음() {
        LocalMlDataStore store = new LocalMlDataStore(dir.toString());

        assertThatThrownBy(() -> store.write("../outside.csv", "x")).isInstanceOf(MlDataException.class);
    }
}
