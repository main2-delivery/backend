package com.main2.delivery.store.service.ingredient;

import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.ingredient.IngredientCreateRequest;
import com.main2.delivery.store.dto.ingredient.IngredientResponse;
import com.main2.delivery.store.dto.ingredient.IngredientUpdateRequest;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.CustomColumnRepository;
import com.main2.delivery.store.repository.CustomColumnRow;
import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.IngredientRepository.StockLevel;
import com.main2.delivery.store.repository.RecipeRepository;
import com.main2.delivery.store.repository.StockLedgerEntry;
import com.main2.delivery.store.repository.StockLedgerRepository;
import com.main2.delivery.store.service.autoorder.AutoOrderCheckEvent;
import com.main2.delivery.store.service.customcolumn.CustomValueConverter;
import com.main2.delivery.store.tenant.CurrentTenant;
import com.main2.delivery.store.tenant.TenantContext;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class IngredientService {
    private final IngredientRepository ingredientRepository;
    private final CustomColumnRepository customColumnRepository;
    private final StockLedgerRepository stockLedgerRepository;
    private final RecipeRepository recipeRepository;
    private final ApplicationEventPublisher eventPublisher;

    public List<IngredientResponse> getIngredients(){
        List<CustomColumnRow> columns = customColumnRepository.findAll();
        return ingredientRepository.findAll(columns).stream()
                .map(IngredientResponse::from)
                .toList();
    }

    @Transactional 
    public IngredientResponse create(IngredientCreateRequest req){
        String name = req.name().strip();
        List<CustomColumnRow> columns = customColumnRepository.findAll();
        Map<String, Object> customValues = CustomValueConverter.convert(req.customValues(), columns);
        
        Long id;
        try{
            id = ingredientRepository.save(name, req.unit(), req.stock(), req.safetyStock(), customValues);
        } catch (DuplicateKeyException e){
            throw new BusinessException(StoreErrorCode.INGREDIENT_ALREADY_EXISTS);
        }

        stockLedgerRepository.insert(StockLedgerEntry.initial(id, req.stock()));    // 원장 추가

        return findResponse(id, columns);
    }

    public List<IngredientResponse> getLowStock(){
        List<CustomColumnRow> columns = customColumnRepository.findAll();
        return ingredientRepository.findLowStock(columns).stream()
                .map(IngredientResponse::from)
                .toList();
    }

    // [목적] 이름·안전재고·항목 값 수정
    //  안전재고를 올려서 지금 재고가 안전재고 밑이 되면 커밋 뒤 자동 발주 확인 (DUDU-42)
    //  재고·안전재고를 잠그고 읽음 → 그 사이 주문 차감이 끼어들어 "밑이 됐는지"를 잘못 보지 않게
    @Transactional
    public IngredientResponse update(Long ingredientId, IngredientUpdateRequest req){
        String name = req.name().strip();
        List<CustomColumnRow> columns = customColumnRepository.findAll();
        Map<String, Object> customValues = CustomValueConverter.convert(req.customValues(), columns);
        StockLevel before = ingredientRepository.findLevelForUpdate(ingredientId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND));
        int updated;
        try{
            updated = ingredientRepository.update(ingredientId, name, req.safetyStock(), customValues);
        }catch(DuplicateKeyException e){
            throw new BusinessException(StoreErrorCode.INGREDIENT_ALREADY_EXISTS);  // 다른 재료와 이름 겹침
        }
        if (updated == 0){
            throw new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND);
        }
        if (becameBelow(before.stock(), before.safetyStock(), req.safetyStock())){
            CurrentTenant tenant = TenantContext.get();
            eventPublisher.publishEvent(new AutoOrderCheckEvent(tenant.storeId(), tenant.schemaName(), List.of(ingredientId)));
        }

        return findResponse(ingredientId, columns);
    }

        // [목적] 삭제 표시. 레시피에 쓰이면 409 로 막음
    //  순서: 먼저 삭제 표시(UPDATE = 이 재료 행 잠금) → 그다음 레시피 확인 → 쓰이면 예외로 되돌림
    //  레시피 저장은 재료를 FOR SHARE 로 잠그므로, 둘이 동시에 와도 한쪽이 끝날 때까지 기다림
    @Transactional
    public void delete(Long ingredientId){
        if (ingredientRepository.softDelete(ingredientId) == 0 ){
            throw new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND);   // 없거나 이미 삭제 -> 404
        }
        List<String> menuNames = recipeRepository.findActiveMenuNamesUsing(ingredientId);
        if (!menuNames.isEmpty()){
            throw new BusinessException(StoreErrorCode.INGREDIENT_IN_RECIPE,
                    String.join(", ", menuNames) + " 레시피에서 쓰는 재료입니다. 레시피에서 먼저 빼 주세요.");
        }
    }

    // 안전재고를 바꾼 결과 재고가 처음으로 안전재고 밑이 됐나 (원래 밑이었으면 이미 확인했으므로 아님)
    static boolean becameBelow(long stock, long oldSafety, long newSafety){
        boolean wasBelow = oldSafety > 0 && stock < oldSafety;
        boolean isBelow = newSafety > 0 && stock < newSafety;
        return isBelow && !wasBelow;
    }

    // [목적] 재료 하나를 항목 값까지 담아 응답으로 (등록, 수정 공통)
    private IngredientResponse findResponse(Long ingredientId, List<CustomColumnRow> columns){
        return ingredientRepository.findById(ingredientId, columns)
                .map(IngredientResponse::from)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND));
    }
}
