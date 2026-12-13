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
import com.main2.delivery.store.dto.supplier.SupplierDetailResponse;
import com.main2.delivery.store.dto.supplier.SupplierRequest;
import com.main2.delivery.store.dto.supplier.SupplierResponse;
import com.main2.delivery.store.service.supplier.SupplierService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/saas/stores/{storeId}/suppliers")
public class SupplierController {
    private final SupplierService supplierService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<SupplierResponse> create(@Valid @RequestBody SupplierRequest request){
        return ApiResponse.ok(supplierService.create(request));
    }

    @GetMapping
    public ApiResponse<List<SupplierResponse>> list(){
        return ApiResponse.ok(supplierService.getSuppliers());
    }

    @GetMapping("/{supplierId}")
    public ApiResponse<SupplierDetailResponse> detail(@PathVariable Long supplierId){
        return ApiResponse.ok(supplierService.getSupplier(supplierId));
    }

    @PutMapping("/{supplierId}")
    public ApiResponse<SupplierResponse> update(@PathVariable Long supplierId,
                                                @Valid @RequestBody SupplierRequest request){
        return ApiResponse.ok(supplierService.update(supplierId, request));
    }

    @DeleteMapping("/{supplierId}")
    public ApiResponse<Void> delete(@PathVariable Long supplierId){
        supplierService.delete(supplierId);
        return ApiResponse.ok();
    }
}
