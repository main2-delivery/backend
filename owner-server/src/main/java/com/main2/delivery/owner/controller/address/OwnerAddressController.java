package com.main2.delivery.owner.controller.address;

import com.main2.delivery.common.response.ApiResponse;
import com.main2.delivery.owner.dto.address.AddressSearchResponseDto;
import com.main2.delivery.owner.service.address.OwnerAddressService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 점주 주소 검색 API (로그인한 점주만, /api/owner/** 보안 규칙)
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/owner/addresses")
public class OwnerAddressController {

    private final OwnerAddressService ownerAddressService;

    // 검색어로 도로명 주소 후보 목록. keyword 가 없거나 비어 있으면 400
    @GetMapping("/search")
    public ApiResponse<List<AddressSearchResponseDto>> search(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(ownerAddressService.search(keyword));
    }
}
