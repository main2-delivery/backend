package com.main2.delivery.customer.dto.address;

import java.math.BigDecimal;

import com.main2.delivery.common.geocode.AddressCandidate;

import lombok.Getter;

// 주소 검색 결과 한 건 (앱 AddressSearchResult 와 같은 모양)
@Getter
public class AddressSearchResponse {

    private final String roadAddress;
    private final String buildingName;
    private final String zipCode;
    private final String jibun;
    private final BigDecimal lat;
    private final BigDecimal lng;

    // 후보를 받아서 응답용으로 옮겨 담음
    public AddressSearchResponse(AddressCandidate candidate) {
        this.roadAddress = candidate.getRoadAddress();
        this.buildingName = candidate.getBuildingName();
        this.zipCode = candidate.getZipCode();
        this.jibun = candidate.getJibun();
        this.lat = candidate.getLat();
        this.lng = candidate.getLng();
    }
}