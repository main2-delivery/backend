package com.main2.delivery.common.geocode;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

// 카카오 주소 검색 응답 DTO (x = 경도, y = 위도)
// 좌표 변환(geocode)은 x, y만 쓰고, 주소 검색(searchAddresses)은 주소 이름들까지 씀
@Data
@NoArgsConstructor
public class KakaoAddressResponse {
    private List<Document> documents = new ArrayList<>();

    @Data
    @NoArgsConstructor
    public static class Document {
        private String x;
        private String y;
        // 결과 종류: REGION(지역) / ROAD(도로명) / REGION_ADDR(지번) / ROAD_ADDR(도로명 주소)
        // "관악구" 같은 지역 결과(REGION)는 고를 수 없는 결과라서 검색 목록에서 뺌
        @JsonProperty("address_type")
        private String addressType;
        private Address address;                // 지번 주소
        @JsonProperty("road_address")
        private RoadAddress roadAddress;        // 도로명 주소 (지번만 있는 결과는 null)
    }

    @Data
    @NoArgsConstructor
    public static class Address {
        @JsonProperty("address_name")
        private String addressName;             // 예) 서울 금천구 독산동 1-1
    }

    @Data
    @NoArgsConstructor
    public static class RoadAddress {
        @JsonProperty("address_name")
        private String addressName;             // 예) 서울 금천구 금하로 816
        @JsonProperty("building_name")
        private String buildingName;            // 건물명
        @JsonProperty("zone_no")
        private String zoneNo;                  // 우편번호(구역 번호)
    }
}