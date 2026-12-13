package com.main2.delivery.store.controller.customcolumn;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.customcolumn.CustomColumnCreateRequest;
import com.main2.delivery.store.dto.customcolumn.CustomColumnResponse;
import com.main2.delivery.store.dto.customcolumn.CustomUnitResponse;
import com.main2.delivery.store.service.customcolumn.CustomColumnService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController 
@RequiredArgsConstructor 
@RequestMapping("/api/owner/saas/stores/{storeId}/custom-columns")
public class CustomColumnController {
    private final CustomColumnService customColumnService;

    @GetMapping
    public ApiResponse<List<CustomColumnResponse>> list(){
        return ApiResponse.ok(customColumnService.getColumns());
    }

    @GetMapping("/units")
    public ApiResponse<List<CustomUnitResponse>> units(){
        return ApiResponse.ok(customColumnService.getUnits());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CustomColumnResponse> create(@Valid @RequestBody CustomColumnCreateRequest request){
        return ApiResponse.ok(customColumnService.create(request));
    }

    @DeleteMapping("/{customColumnId}")
    public ApiResponse<Void> delete(@PathVariable Long customColumnId){
        customColumnService.delete(customColumnId);
        return ApiResponse.ok();
    }
}
