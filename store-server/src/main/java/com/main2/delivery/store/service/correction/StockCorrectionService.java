package com.main2.delivery.store.service.correction;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.client.StockCorrectionClient;
import com.main2.delivery.store.client.StockCorrectionClient.FitRequest;
import com.main2.delivery.store.client.StockCorrectionClient.FitResult;
import com.main2.delivery.store.client.StockCorrectionClient.IngredientIn;
import com.main2.delivery.store.client.StockCorrectionClient.IngredientOut;
import com.main2.delivery.store.client.StockCorrectionClient.IntervalIn;
import com.main2.delivery.store.dto.correction.CorrectionResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.CorrectionRow;
import com.main2.delivery.store.repository.CorrectionSuggestionRepository;
import com.main2.delivery.store.repository.RecipeRepository;
import com.main2.delivery.store.repository.StocktakeInterval;
import com.main2.delivery.store.repository.StocktakeIntervalRepository;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// [목적] 실사 보정 (DUDU-65): 재료의 실사 구간 전부 + 지금 레시피 → ml-python 계산 → 결과 저장, 점주 반영·넘기기
//  매장은 부르는 쪽이 TenantContext 로 정해 둠 (API 는 TenantInterceptor, 실사 후 계산은 CorrectionTrigger)
@Slf4j
@Service
@RequiredArgsConstructor
public class StockCorrectionService {
    private final StocktakeIntervalRepository intervalRepository;
    private final RecipeRepository recipeRepository;
    private final CorrectionSuggestionRepository suggestionRepository;
    private final StockCorrectionClient client;
    private final CorrectionWriter writer;

    // [목적] 재료 하나 다시 계산. ml-python 호출은 트랜잭션 밖, 저장만 짧은 트랜잭션 (저장은 CorrectionWriter)
    public void recompute(Long ingredientId){
        Map<Long, Long> recipe = recipeRepository.findQuantitiesByIngredient(ingredientId);
        if (recipe.isEmpty()){
            return;                                                   // 이 재료를 쓰는 메뉴가 없음 → 보정할 레시피가 없음
        }
        List<StocktakeInterval> intervals = intervalRepository.findAll(ingredientId);
        List<IntervalIn> payload = intervals.stream()
                .map(iv -> new IntervalIn(iv.startAt(), iv.endAt(), iv.actualUsage(), iv.startStock(), iv.endStock(), iv.sold()))
                .toList();
        FitResult result = client.fit(new FitRequest(TenantContext.get().storeId(),
                List.of(new IngredientIn(ingredientId, recipe, payload))));
        IngredientOut out = result == null || result.ingredients() == null || result.ingredients().isEmpty()
                ? null : result.ingredients().get(0);
        if (out == null || !Boolean.TRUE.equals(out.computed())){
            log.info("실사 보정 아직 계산 안 함 (구간 {}개) storeId={} ingredientId={}",
                    intervals.size(), TenantContext.get().storeId(), ingredientId);
            return;
        }
        writer.save(ingredientId, out);
    }

    // [목적] 점주에게 보여줄 답 안 한 제안
    public List<CorrectionResponse> getPending(){
        return suggestionRepository.findPending().stream().map(CorrectionResponse::from).toList();
    }

    // [목적] 반영: 레시피 숫자를 제안 값으로. 제안 뒤에 레시피가 바뀌었으면 막음 (다음 실사에서 새 기준으로 다시 계산)
    @Transactional
    public CorrectionResponse apply(Long suggestionId){
        CorrectionRow row = pendingRow(suggestionId);
        int updated = recipeRepository.updateQuantityIf(row.menuId(), row.ingredientId(), row.recipeQty(), row.newQty());
        if (updated == 0){
            suggestionRepository.respond(suggestionId, "SUPERSEDED");
            throw new BusinessException(StoreErrorCode.CORRECTION_STALE);
        }
        suggestionRepository.respond(suggestionId, "APPLIED");
        return CorrectionResponse.from(suggestionRepository.findByIdForUpdate(suggestionId).orElseThrow());
    }

    // [목적] 나중에: 이번 제안은 넘김. 레시피는 그대로, 다음 실사 때 다시 계산
    @Transactional
    public CorrectionResponse dismiss(Long suggestionId){
        pendingRow(suggestionId);
        suggestionRepository.respond(suggestionId, "DISMISSED");
        return CorrectionResponse.from(suggestionRepository.findByIdForUpdate(suggestionId).orElseThrow());
    }

    private CorrectionRow pendingRow(Long suggestionId){
        CorrectionRow row = suggestionRepository.findByIdForUpdate(suggestionId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.CORRECTION_NOT_FOUND));
        if (!"PENDING".equals(row.status())){
            throw new BusinessException(StoreErrorCode.CORRECTION_NOT_PENDING);
        }
        return row;
    }
}
