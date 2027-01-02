package com.main2.delivery.store.controller.inbound;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.store.dto.inbound.InboundCreateRequest;
import com.main2.delivery.store.dto.inbound.InboundPageResponse;
import com.main2.delivery.store.dto.inbound.InboundResponse;
import com.main2.delivery.store.service.inbound.InboundService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import com.main2.delivery.store.support.IdempotencyKey;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/saas/stores/{storeId}/inbounds")
public class InboundController {
    private final InboundService inboundService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<InboundResponse> create(@Valid @RequestBody InboundCreateRequest request,
                                               @RequestHeader(value = IdempotencyKey.HEADER, required = false) String idempotencyKey){
        return ApiResponse.ok(inboundService.create(request, IdempotencyKey.normalize(idempotencyKey)));
    }

    @GetMapping
    public ApiResponse<InboundPageResponse> list(
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long before,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size 는 1 이상입니다.")
            @Max(value = 100, message = "size 는 100 이하입니다.") int size){
        return ApiResponse.ok(inboundService.getInbounds(supplierId, from, to, before, size));
    }

    @GetMapping("/{inboundId}")
    public ApiResponse<InboundResponse> detail(@PathVariable Long inboundId){
        return ApiResponse.ok(inboundService.getInbound(inboundId));
    }
}
