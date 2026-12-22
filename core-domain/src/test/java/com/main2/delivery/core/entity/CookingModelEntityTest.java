package com.main2.delivery.core.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

// 재학습 기록 (DUDU-116, V30)
class CookingModelEntityTest {

    private static final LocalDateTime T = LocalDateTime.of(2026, 12, 23, 3, 0);
    private static final CookingModelEntity.Scores OLD = new CookingModelEntity.Scores(8.0, 1.0, 0.5);
    private static final CookingModelEntity.Scores NEW = new CookingModelEntity.Scores(1.5, 0.6, 0.7);

    private CookingModelEntity model(boolean promoted) {
        return CookingModelEntity.of("demo-1", CookingDataSource.DEMO, "original", promoted, 28, 12, T, OLD, NEW, 0.4, T);
    }

    @Test
    @DisplayName("교체되면 ACTIVE + 활성 시각, 탈락하면 REJECTED")
    void status() {
        assertThat(model(true).getStatus()).isEqualTo(CookingModelStatus.ACTIVE);
        assertThat(model(true).getActivatedAt()).isEqualTo(T);
        assertThat(model(false).getStatus()).isEqualTo(CookingModelStatus.REJECTED);
        assertThat(model(false).getActivatedAt()).isNull();
        assertThat(model(true).getOldMae()).isEqualTo(8.0);
        assertThat(model(true).getNewCoverage()).isEqualTo(0.7);
    }

    @Test
    @DisplayName("ACTIVE 만 RETIRED 로 내릴 수 있음")
    void retire() {
        CookingModelEntity active = model(true);
        active.retire(T.plusMinutes(5));
        assertThat(active.getStatus()).isEqualTo(CookingModelStatus.RETIRED);
        assertThat(active.getRetiredAt()).isEqualTo(T.plusMinutes(5));
        assertThatThrownBy(() -> model(false).retire(T)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("ml-python 계약 값은 소문자")
    void code() {
        assertThat(CookingDataSource.DEMO.code()).isEqualTo("demo");
        assertThat(CookingDataSource.REAL.code()).isEqualTo("real");
    }
}
