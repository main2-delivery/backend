package com.main2.delivery.owner.service.address;

import com.main2.delivery.common.exception.BusinessException;
import com.main2.delivery.common.exception.CommonErrorCode;
import com.main2.delivery.common.geocode.GeoCodingService;
import com.main2.delivery.owner.dto.address.AddressSearchResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

// 점주 주소 검색 (입점 신청·가게 주소 수정 때 도로명 주소 고르기). 카카오 검색은 common GeoCodingService 를 그대로 씀
@Service
@RequiredArgsConstructor
public class OwnerAddressService {

    private final GeoCodingService geoCodingService;

    // 검색어로 주소 후보 목록 (저장은 하지 않음). 키가 없거나 카카오 호출이 실패하면 빈 목록
    public List<AddressSearchResponseDto> search(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new BusinessException(CommonErrorCode.COMMON_INVALID_INPUT, "검색어를 입력해 주세요");
        }
        List<AddressSearchResponseDto> result = new ArrayList<>();
        geoCodingService.searchAddresses(keyword.trim())
                .forEach(candidate -> result.add(AddressSearchResponseDto.from(candidate)));
        return result;
    }
}
