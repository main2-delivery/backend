package com.main2.delivery.common.geocode;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

// 카카오 좌표 → 주소 변환 응답 DTO (현재 위치로 찾기에서 사용)
@Data
@NoArgsConstructor
public class KakaoCoordResponse {
    private List<Document> documents = new ArrayList<>();

    @Data
    @NoArgsConstructor
    public static class Document {
        private KakaoAddressResponse.Address address;           // 지번 주소
        @JsonProperty("road_address")
        private KakaoAddressResponse.RoadAddress roadAddress;   // 도로명 주소 (없으면 null)
    }
}