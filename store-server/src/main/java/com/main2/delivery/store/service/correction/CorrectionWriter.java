package com.main2.delivery.store.service.correction;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.store.client.StockCorrectionClient.IngredientOut;
import com.main2.delivery.store.client.StockCorrectionClient.MenuOut;
import com.main2.delivery.store.repository.CorrectionSuggestionRepository;

import lombok.RequiredArgsConstructor;

// [목적] 보정 계산 결과 저장 (짧은 트랜잭션). ml-python 호출은 트랜잭션 밖에서 하고 저장만 여기서
//  StockCorrectionService 와 나눈 이유: @Transactional 은 다른 빈에서 불러야 적용됨
@Component
@RequiredArgsConstructor
public class CorrectionWriter {
    private final CorrectionSuggestionRepository suggestionRepository;

    @Transactional
    public void save(Long ingredientId, IngredientOut out){
        suggestionRepository.supersedePending(ingredientId);           // 답 안 한 이전 제안은 새 계산으로 대체
        for (MenuOut m : out.menus()){
            suggestionRepository.insert(ingredientId, m.menuId(), out.intervalCount(), m.recipeQty(), m.k(), m.sd(),
                    out.kCommon(), out.wastePerDay(), m.newQty(), Boolean.TRUE.equals(m.suggest()));
        }
    }
}
