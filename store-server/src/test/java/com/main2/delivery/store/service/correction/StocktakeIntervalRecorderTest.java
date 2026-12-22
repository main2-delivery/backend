package com.main2.delivery.store.service.correction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.main2.delivery.store.repository.StocktakeInterval;
import com.main2.delivery.store.repository.StocktakeIntervalRepository;
import com.main2.delivery.store.repository.StocktakeIntervalRepository.CountPoint;

// 실사 구간 요약: 직전에 센 기록 ~ 이번 실사 (DUDU-65)
@ExtendWith(MockitoExtension.class)
class StocktakeIntervalRecorderTest {

    @Mock StocktakeIntervalRepository repository;
    @InjectMocks StocktakeIntervalRecorder recorder;

    private static final LocalDateTime START = LocalDateTime.of(2026, 1, 4, 21, 30);
    private static final LocalDateTime END = LocalDateTime.of(2026, 1, 10, 21, 30);

    @Test
    @DisplayName("실제 사용량 = 앞 실사 + 입고 − 사유 있는 폐기 − 이번 실사, 그 사이 메뉴별 판매 수와 함께 저장")
    void record_interval(){
        given(repository.findPreviousCount(2L, 500L)).willReturn(Optional.of(new CountPoint(100L, 100_000L, START)));
        given(repository.findCount(500L)).willReturn(new CountPoint(500L, 9_800L, END));
        given(repository.sumBetween(2L, 100L, 500L)).willReturn(new long[]{12_000L, 1_000L});
        given(repository.soldBetween(START, END)).willReturn(Map.of(42528L, 420L, 42532L, 85L));
        given(repository.insert(any())).willReturn(33L);

        assertThat(recorder.record(2L, 500L)).contains(33L);

        ArgumentCaptor<StocktakeInterval> saved = ArgumentCaptor.forClass(StocktakeInterval.class);
        verify(repository).insert(saved.capture());
        StocktakeInterval iv = saved.getValue();
        assertThat(iv.actualUsage()).isEqualTo(100_000L + 12_000L - 1_000L - 9_800L);
        assertThat(iv.startLedgerId()).isEqualTo(100L);
        assertThat(iv.endLedgerId()).isEqualTo(500L);
        assertThat(iv.sold()).containsEntry(42528L, 420L);
    }

    @Test
    @DisplayName("앞에 센 기록이 없으면 구간을 만들지 않는다")
    void record_noPrevious(){
        given(repository.findPreviousCount(2L, 500L)).willReturn(Optional.empty());

        assertThat(recorder.record(2L, 500L)).isEmpty();

        verify(repository, never()).insert(any());
    }
}
