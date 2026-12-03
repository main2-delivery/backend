package com.main2.delivery.store.service.ingredient;

import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.store.dto.ingredient.IngredientCreateRequest;
import com.main2.delivery.store.dto.ingredient.IngredientResponse;
import com.main2.delivery.store.exception.StoreErrorCode;
import com.main2.delivery.store.repository.IngredientRepository;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class IngredientService {
    private final IngredientRepository ingredientRepository;

    public List<IngredientResponse> getIngredients(){
        return ingredientRepository.findAll().stream()
                .map(IngredientResponse::from)
                .toList();
    }

    public IngredientResponse create(IngredientCreateRequest req){
        String name = req.name().strip();
        try{
            Long id = ingredientRepository.save(name, req.unit(), req.stock(), req.safetyStock());
            
            return new IngredientResponse(id, name, req.unit(), req.stock(), req.safetyStock());
        } catch (DuplicateKeyException e){
            throw new BusinessException(StoreErrorCode.INGREDIENT_ALREADY_EXISTS);
        }
    }
}
