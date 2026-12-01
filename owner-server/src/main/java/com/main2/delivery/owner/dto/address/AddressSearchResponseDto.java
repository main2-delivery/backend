package com.main2.delivery.owner.dto.address;

import com.main2.delivery.common.geocode.AddressCandidate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

// 주소 검색 결과 한 건 (고객 서버 AddressSearchResponse 와 같은 칸 이름)
@Getter
@Builder
@AllArgsConstructor
public class AddressSearchResponseDto {
    private String roadAddress;     // 도로명 주소 (도로명이 없는 곳은 지번 주소)
    private String buildingName;    // 건물명 (없으면 빈 문자열)
    private String zipCode;         // 우편번호 (없으면 빈 문자열)
    private String jibun;           // 지번 주소
    private BigDecimal lat;
    private BigDecimal lng;

    public static AddressSearchResponseDto from(AddressCandidate candidate) {
        return AddressSearchResponseDto.builder()
                .roadAddress(candidate.getRoadAddress())
                .buildingName(candidate.getBuildingName())
                .zipCode(candidate.getZipCode())
                .jibun(candidate.getJibun())
                .lat(candidate.getLat())
                .lng(candidate.getLng())
                .build();
    }
}
