package com.main2.delivery.store.controller.supplier;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.supplier.IngredientSupplierCreateRequest;
import com.main2.delivery.store.dto.supplier.IngredientSupplierResponse;
import com.main2.delivery.store.dto.supplier.IngredientSupplierUpdateRequest;
import com.main2.delivery.store.service.supplier.IngredientSupplierService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/saas/stores/{storeId}")
public class IngredientSupplierController {
    private final IngredientSupplierService ingredientSupplierService;

    @GetMapping("/ingredients/{ingredientId}/suppliers")
    public ApiResponse<List<IngredientSupplierResponse>> list(@PathVariable Long ingredientId){
        return ApiResponse.ok(ingredientSupplierService.getByIngredient(ingredientId));
    }

    @PostMapping("/ingredients/{ingredientId}/suppliers")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<IngredientSupplierResponse> create(@PathVariable Long ingredientId,
                                                          @Valid @RequestBody IngredientSupplierCreateRequest request){
        return ApiResponse.ok(ingredientSupplierService.create(ingredientId, request));
    }

    @PutMapping("/ingredient-suppliers/{ingredientSupplierId}")
    public ApiResponse<IngredientSupplierResponse> update(@PathVariable Long ingredientSupplierId,
                                                          @Valid @RequestBody IngredientSupplierUpdateRequest request){
        return ApiResponse.ok(ingredientSupplierService.update(ingredientSupplierId, request));
    }

    @PutMapping("/ingredient-suppliers/{ingredientSupplierId}/default")
    public ApiResponse<IngredientSupplierResponse> setDefault(@PathVariable Long ingredientSupplierId){
        return ApiResponse.ok(ingredientSupplierService.setDefault(ingredientSupplierId));
    }

    @DeleteMapping("/ingredient-suppliers/{ingredientSupplierId}")
    public ApiResponse<Void> delete(@PathVariable Long ingredientSupplierId){
        ingredientSupplierService.delete(ingredientSupplierId);
        return ApiResponse.ok();
    }
}
