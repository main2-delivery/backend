package com.main2.delivery.store.controller.ledger;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.ledger.AdjustReasonResponse;
import com.main2.delivery.store.dto.ledger.AdjustRequest;
import com.main2.delivery.store.dto.ledger.AdjustResponse;
import com.main2.delivery.store.service.ledger.StockLedgerService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/saas/stores/{storeId}")
public class StockLedgerController {
    private final StockLedgerService stockLedgerService;

    @PostMapping("/ingredients/{ingredientId}/adjust")
    public ApiResponse<AdjustResponse> adjust(@PathVariable Long ingredientId,
                                                @Valid @RequestBody AdjustRequest request
    ){
        return ApiResponse.ok(stockLedgerService.adjust(ingredientId, request));
    }

    @GetMapping("/adjust-reasons")
    public ApiResponse<List<AdjustReasonResponse>> adjustReasons(){
        return ApiResponse.ok(stockLedgerService.getAdjustReasons());
    }
}
