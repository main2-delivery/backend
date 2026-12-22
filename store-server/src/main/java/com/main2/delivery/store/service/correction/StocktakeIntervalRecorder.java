package com.main2.delivery.store.service.correction;

import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.main2.delivery.store.repository.StocktakeInterval;
import com.main2.delivery.store.repository.StocktakeIntervalRepository;
import com.main2.delivery.store.repository.StocktakeIntervalRepository.CountPoint;

import lombok.RequiredArgsConstructor;

// [목적] 실사를 저장할 때, 직전에 센 기록부터 이번 실사까지를 실사 구간 한 줄로 요약해 저장 (DUDU-65)
//  부르는 쪽(StockLedgerService.adjust)의 트랜잭션 안에서 돈다 → 실사 저장과 구간 저장이 같이 성공하거나 같이 실패
//  직전 기록 = 직전 실사 또는 처음 등록(INITIAL). 처음 등록 수량도 점주가 센 값이라 구간의 시작으로 씀
@Component
@RequiredArgsConstructor
public class StocktakeIntervalRecorder {
    private final StocktakeIntervalRepository repository;

    public Optional<Long> record(Long ingredientId, Long stocktakeLedgerId){
        Optional<CountPoint> previous = repository.findPreviousCount(ingredientId, stocktakeLedgerId);
        if (previous.isEmpty()){
            return Optional.empty();                                   // 비교할 앞 기록이 없음 (원장이 없던 옛 재료 등)
        }
        CountPoint start = previous.get();
        CountPoint end = repository.findCount(stocktakeLedgerId);
        long[] sums = repository.sumBetween(ingredientId, start.ledgerId(), end.ledgerId());
        long inbound = sums[0], explained = sums[1];
        long actualUsage = start.stock() + inbound - explained - end.stock();
        Map<Long, Long> sold = repository.soldBetween(start.at(), end.at());
        return Optional.of(repository.insert(new StocktakeInterval(null, ingredientId, start.ledgerId(), end.ledgerId(),
                start.at(), end.at(), start.stock(), end.stock(), inbound, explained, actualUsage, sold)));
    }
}
