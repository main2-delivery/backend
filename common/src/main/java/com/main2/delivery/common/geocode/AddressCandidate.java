package com.main2.delivery.common.geocode;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Getter;

// 주소 검색 결과 한 건 (카카오 주소 검색 후보)
@Getter 
@AllArgsConstructor 

public class AddressCandidate {
    private final String roadAddress;       // 도로명 주소 (도로명이 없는 결과는 지번 주소)
    private final String buildingName;      // 건물명 (없으면 빈 문자열)
    private final String zipCode;           // 우퍈번호 (없으면 빈 문자열)
    private final String jibun;             // 지번주소
    private final BigDecimal lat;           // 위도
    private final BigDecimal lng;           // 경도

}
