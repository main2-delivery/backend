package com.main2.delivery.store.controller.ingredient;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.ingredient.IngredientCreateRequest;
import com.main2.delivery.store.dto.ingredient.IngredientResponse;
import com.main2.delivery.store.service.ingredient.IngredientService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController 
@RequiredArgsConstructor 
@RequestMapping("/api/owner/saas/stores/{storeId}/ingredients")
public class IngredientController {
    private final IngredientService ingredientService;

    @GetMapping
    public ApiResponse<List<IngredientResponse>> list(){
        return ApiResponse.ok(ingredientService.getIngredients());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<IngredientResponse> create(@Valid @RequestBody IngredientCreateRequest request){
        return ApiResponse.ok(ingredientService.create(request));
    }
}
