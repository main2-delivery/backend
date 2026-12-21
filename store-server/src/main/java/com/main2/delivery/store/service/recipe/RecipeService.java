package com.main2.delivery.store.service.recipe;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.recipe.RecipeItemRequest;
import com.main2.delivery.store.dto.recipe.RecipeItemResponse;
import com.main2.delivery.store.dto.recipe.RecipeResponse;
import com.main2.delivery.store.dto.recipe.RecipeUpdateRequest;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.IngredientRepository;
import com.main2.delivery.store.repository.MenuRepository;
import com.main2.delivery.store.repository.RecipeRepository;

import lombok.RequiredArgsConstructor;

// [목적] 메뉴 레시피 조회·통째로 저장
@Service
@RequiredArgsConstructor
public class RecipeService {
    private final RecipeRepository recipeRepository;
    private final MenuRepository menuRepository;
    private final IngredientRepository ingredientRepository;

    public RecipeResponse getRecipe(Long menuId){
        String menuName = findMenuName(menuId);
        return toResponse(menuId, menuName);
    }

    // [목적] 지우고 다시 넣기를 한 트랜잭션으로 → 중간에 실패하면 예전 레시피 그대로
    @Transactional
    public RecipeResponse replace(Long menuId, RecipeUpdateRequest req){
        String menuName = findMenuName(menuId);
        List<RecipeItemRequest> items = req.items();

        // 같은 재료 두 줄 → 400 (합쳐서 보내야 함)
        Set<Long> ids = new HashSet<>();
        for (RecipeItemRequest item : items){
            if (!ids.add(item.ingredientId())){
                throw new BusinessException(StoreErrorCode.ITEM_INGREDIENT_DUPLICATED);
            }
        }
        // 없는 재료·삭제된 재료가 하나라도 있으면 404. 확인과 동시에 잠가서 저장 끝날 때까지 삭제 못 하게
        if (!ids.isEmpty() && ingredientRepository.countActiveForShare(List.copyOf(ids)) != ids.size()){
            throw new BusinessException(StoreErrorCode.INGREDIENT_NOT_FOUND);
        }

        recipeRepository.deleteByMenuId(menuId);
        for (RecipeItemRequest item : items){
            recipeRepository.insert(menuId, item.ingredientId(), item.quantity());
        }
        return toResponse(menuId, menuName);
    }

    private String findMenuName(Long menuId){
        return menuRepository.findActiveName(menuId)
                .orElseThrow(() -> new BusinessException(StoreErrorCode.MENU_NOT_FOUND));
    }

    private RecipeResponse toResponse(Long menuId, String menuName){
        List<RecipeItemResponse> items = recipeRepository.findByMenuId(menuId).stream()
                .map(RecipeItemResponse::new)
                .toList();
        return new RecipeResponse(menuId, menuName, items);
    }
}