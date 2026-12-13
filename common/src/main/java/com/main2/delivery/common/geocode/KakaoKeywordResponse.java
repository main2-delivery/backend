package com.main2.delivery.common.geocode;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

// 카카오 키워드(장소) 검색 응답 DTO (x = 경도, y = 위도)
// 예) "서울대학교 경영대학" → 장소 이름 + 주소 목록
@Data
@NoArgsConstructor
public class KakaoKeywordResponse {
    private List<Document> documents = new ArrayList<>();

    @Data
    @NoArgsConstructor
    public static class Document {
        @JsonProperty("place_name")
        private String placeName;               // 장소 이름 (예: 서울대학교 경영대학)
        @JsonProperty("address_name")
        private String addressName;             // 지번 주소
        @JsonProperty("road_address_name")
        private String roadAddressName;         // 도로명 주소 (없으면 빈 문자열)
        private String x;                       // 경도
        private String y;                       // 위도
    }
}