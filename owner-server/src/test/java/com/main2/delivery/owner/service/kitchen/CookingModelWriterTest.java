package com.main2.delivery.owner.service.kitchen;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.core.entity.CookingDataSource;
import com.main2.delivery.core.entity.CookingModelEntity;
import com.main2.delivery.core.entity.CookingModelStatus;
import com.main2.delivery.owner.repository.kitchen.CookingModelRepository;

// 재학습 결과 저장: 교체면 이전 ACTIVE 를 내림 (DUDU-116, V30)
@ExtendWith(MockitoExtension.class)
class CookingModelWriterTest {

    private static final LocalDateTime T = LocalDateTime.of(2026, 12, 23, 3, 0);
    private static final CookingModelEntity.Scores S = new CookingModelEntity.Scores(1, 1, 0.75);

    @Mock CookingModelRepository repository;
    @InjectMocks CookingModelWriter writer;

    private static CookingModelEntity model(String version, boolean promoted, LocalDateTime at) {
        return CookingModelEntity.of(version, CookingDataSource.DEMO, "original", promoted, 28, 12, at, S, S, 0.3, at);
    }

    @Test
    @DisplayName("새 모델이 ACTIVE 면 이전 ACTIVE 는 RETIRED")
    void promote() {
        CookingModelEntity old = model("demo-1", true, T);
        CookingModelEntity next = model("demo-2", true, T.plusMinutes(5));
        given(repository.active(CookingDataSource.DEMO)).willReturn(Optional.of(old));
        given(repository.save(next)).willReturn(next);

        writer.record(next);

        assertThat(old.getStatus()).isEqualTo(CookingModelStatus.RETIRED);
        assertThat(old.getRetiredAt()).isEqualTo(T.plusMinutes(5));
    }

    @Test
    @DisplayName("탈락(REJECTED)이면 지금 모델은 그대로")
    void rejected() {
        CookingModelEntity next = model("demo-2", false, T);
        given(repository.save(next)).willReturn(next);

        writer.record(next);

        verify(repository, never()).active(CookingDataSource.DEMO);
    }
}
