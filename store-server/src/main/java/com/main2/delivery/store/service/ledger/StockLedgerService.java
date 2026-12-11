package com.main2.delivery.store.service.ledger;

import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.ledger.AdjustReasonResponse;
import com.main2.delivery.store.dto.ledger.AdjustRequest;
import com.main2.delivery.store.dto.ledger.AdjustResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.StockLedgerEntry;
import com.main2.delivery.store.repository.StockLedgerRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StockLedgerService {
    private final IngredientRepository ingredientRepository;
    private final StockLedgerRepository stockLedgerRepository;

    // [목적] 조정: 잠그고 읽기 -> 차이 계산 -> 수량 변경 -> 원장 기록 (한 트랜잭션)
    //      차이가 0이어도 기록 ("이날 세어 봤고 맞았다"는 실사 기록)
    @Transactional
    public AdjustResponse adjust(Long ingredientId, AdjustRequest req){
        Long current = ingredientRepository.findStockForUpdate(ingredientId)
                        .orElseThrow(() -> new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND));
        
        long actual = req.actualStock();
        long delta = actual - current;

        ingredientRepository.updateStock(ingredientId, actual);
        stockLedgerRepository.insert(StockLedgerEntry.adjust(ingredientId, delta, actual, req.reason()));

        return new AdjustResponse(ingredientId, delta, actual, req.reason());
    }

    // [목적] 화면 드롭다운용 사유 목록
    public List<AdjustReasonResponse> getAdjustReasons(){
        return Arrays.stream(AdjustReason.values())
                .map(r -> new AdjustReasonResponse(r.name(), r.getLabel()))
                .toList();
    }
}
